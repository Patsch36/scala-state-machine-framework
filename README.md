# State Machine Framework

A compile-time state machine library for Scala 3. Transitions between states are validated by the **compiler**, not by runtime checks. Invalid transitions don't throw exceptions — they don't compile.

---

## The Bug That Inspired This

```scala
// Production code, circa last Tuesday
def processOrder(order: Order, event: String): Order =
  (order.status, event) match
    case ("shipped", "cancel")    => order.copy(status = "cancelled")  // ← went live
    case ("delivered", "cancel")  => order.copy(status = "cancelled")  // ← should never happen
    case _                        => order
```

A refund was incorrectly processed as a cancellation. The state machine had no idea a `delivered` order can't be cancelled — it was just a string comparison. The bug shipped, reached production, and cost 3 hours of incident response.

The root cause: **state and transitions lived in runtime logic**, not in the type system.

---

## The Wrong Solution — Enums + Pattern Match

```scala
enum OrderStatus { case Pending, Confirmed, Shipped, Delivered, Cancelled }

def transition(order: Order, event: Event): Order = (order.status, event) match
  case (Pending,   Confirm) => order.copy(status = Confirmed)
  case (Confirmed, Ship)    => order.copy(status = Shipped)
  case (Shipped,   Cancel)  => order.copy(status = Cancelled)  // ← still possible to add this by mistake
  case _ => throw IllegalStateException(s"Invalid: ${order.status} + $event")
```

Better than strings, but:
- Exhaustiveness checks only warn about *missing* cases, not *illegal* ones
- Someone can add a `Shipped → Cancel` case without any type-level pushback
- The `IllegalStateException` is still a runtime failure

---

## The Right Solution — This Framework

```scala
// Illegal transitions don't compile. Literally.
val shipped: StateMachine[Shipped] = ...
shipped.transition(Cancel)
// Error: No given instance of type Transition[Shipped, Cancel.type, ?]
```

State is a **type parameter**, not a field value. The compiler resolves transitions through `given` instances. No `given` → no compilation.

---

## Quick Start

```scala
import statemachine.core.*
import statemachine.examples.order.*
import statemachine.examples.order.OrderTransitions.given

val order: StateMachine[Pending] = StateMachine[Pending]()

val result: StateMachine[Locked] =
  StateMachine[Closed]()
    .transition(OpenDoor)   // StateMachine[Open]
    .transition(CloseDoor)  // StateMachine[Closed]
    .transition(LockDoor)   // StateMachine[Locked]
```

---

## Use Case 1 — Door

```scala
import statemachine.examples.door.*
import statemachine.examples.door.DoorTransitions.given

val door   = StateMachine[Closed]()
val opened = door.transition(OpenDoor)    // StateMachine[Open] ✅
val closed = opened.transition(CloseDoor) // StateMachine[Closed] ✅
val locked = door.transition(LockDoor)    // StateMachine[Locked] ✅

// State-specific API: only available when Open
println(opened.openSince)  // java.time.Instant ✅
println(door.openSince)    // ❌ compile error: value openSince is not a member of StateMachine[Closed]

// Illegal transition:
opened.transition(LockDoor)
// ❌ compile error: No given instance of type Transition[Open, LockDoor.type, ?]
```

**With a guard** (e.g. door is physically blocked):

```scala
import statemachine.examples.door.DoorGuardedTransitions.given

val blockedDoor = StateMachine[Closed](Map("blocked" -> true))
blockedDoor.guardedTransition(OpenDoor) match
  case Right(opened) => println("Door opened")
  case Left(TransitionError.GuardFailed(reason)) => println(s"Blocked: $reason")
```

---

## Use Case 2 — E-Commerce Order Lifecycle

```scala
import statemachine.examples.order.*
import statemachine.examples.order.OrderTransitions.given

// Happy path
val delivered =
  StateMachine[Pending]()
    .transition(Confirm)   // StateMachine[Confirmed]
    .transition(Ship)      // StateMachine[Shipped]
    .transition(Deliver)   // StateMachine[Delivered]

// Cancel is valid from Pending | Confirmed — union type bound
StateMachine[Pending]().transition(Cancel)   // ✅
StateMachine[Pending]().transition(Confirm).transition(Cancel) // ✅

// But NOT from Shipped:
// StateMachine[Shipped]().transition(Cancel)
// ❌ compile error: No given instance of type Transition[Shipped, Cancel.type, ?]
```

The union-type `given` that makes this work:

```scala
given [S <: (Pending | Confirmed)]: Transition[S, Cancel.type, Cancelled] with
  def apply(m: StateMachine[S], _: Cancel.type): StateMachine[Cancelled] =
    StateMachine[Cancelled](m.data)
```

One instance, two states. The compiler resolves it for both.

---

## Use Case 3 — Traffic Light

```scala
import statemachine.examples.traffic.*
import statemachine.examples.traffic.TrafficTransitions.given

// Fixed cycle
val green  = StateMachine[Red]().transition(Tick)    // StateMachine[Green]
val yellow = green.transition(Tick)                   // StateMachine[Yellow]
val red    = yellow.transition(Tick)                  // StateMachine[Red]

// Emergency reset: valid from Green | Yellow (union type)
StateMachine[Red]().transition(Tick).transition(Reset)        // ✅ Green → Red
StateMachine[Red]().transition(Tick).transition(Tick).transition(Reset) // ✅ Yellow → Red

// But not from Red:
// StateMachine[Red]().transition(Reset)
// ❌ compile error: No given instance of type Transition[Red, Reset.type, ?]
```

---

## Observability

```scala
given StateListener[Closed, Open] with
  def onTransition(from: StateMachine[Closed], to: StateMachine[Open]): Unit =
    println(s"Door opened at ${java.time.Instant.now()}")

val door   = StateMachine[Closed]()
val opened = door.transition(OpenDoor) // listener fires automatically
```

The no-op listener in `StateListener.noopListener` is always in scope as a low-priority default — no boilerplate required when observability is not needed.

---

## Serialisation

Serialisation is the **only** place runtime errors can occur. The framework makes the risk explicit:

```scala
import statemachine.serialization.StateCodec

// Encode — always safe
val json: String = StateCodec.serialize(door) // includes "_state": "Closed"

// Decode — may fail if the payload was written by a different state
StateCodec.deserialize[Closed](json) match
  case Right(machine)                          => // safe to use
  case Left(TransitionError.DecodeError(msg))  => // handle gracefully
```

**How we minimise the risk:**

- Every serialised payload carries a `_state` discriminator field
- `deserialize` returns `Either` — never throws, never unsafe-casts
- Decoders are `given` instances: the compiler ensures one exists before you can call `serialize`/`deserialize`
- If the discriminator doesn't match the expected type, you get a `Left` immediately

---

## Defining Your Own State Machine

```scala
import statemachine.core.*
import statemachine.dsl.StateMachineBuilder

// 1. Define phantom state types
sealed trait PaymentState  extends State
sealed trait Authorised    extends PaymentState
sealed trait Captured      extends PaymentState
sealed trait Voided        extends PaymentState

// 2. Define events
case object Capture
case object Void

// 3. Wire transitions
object PaymentTransitions:
  given Transition[Authorised, Capture.type, Captured] with
    def apply(m: StateMachine[Authorised], _: Capture.type): StateMachine[Captured] =
      StateMachine[Captured](m.data)

  given Transition[Authorised, Void.type, Voided] with
    def apply(m: StateMachine[Authorised], _: Void.type): StateMachine[Voided] =
      StateMachine[Voided](m.data)

// 4. Use it
import PaymentTransitions.given

val payment  = StateMachineBuilder[Authorised].withData("amount", 4999).build
val captured = payment.transition(Capture)
```

---

## Scala 3 Features Used

| Feature | Where |
|---|---|
| **Phantom types** | `sealed trait Closed extends State` — state carried in type parameter only |
| **Typeclasses via `given`/`using`** | `Transition[From, Event, To]`, `GuardedTransition`, `StateListener`, `StateEncoder`, `StateDecoder` |
| **Extension methods** | `machine.transition(e)`, `machine.openSince`, `machine.wasRefunded` |
| **Union types as upper bounds** | `given [S <: (Pending \| Confirmed)]: Transition[S, Cancel.type, Cancelled]` |
| **`scala.compiletime.testing`** | Test suite asserts illegal transitions are compile errors, not runtime errors |

---

## Project Structure

```
src/main/scala/statemachine/
├── core/
│   ├── State.scala           # Phantom type traits, StateMachine[S]
│   ├── Transition.scala      # Typeclasses + extension methods
│   ├── TransitionError.scala # TransitionError ADT
│   └── StateListener.scala   # Observability typeclass
├── dsl/
│   └── StateMachineBuilder.scala
└── serialization/
    └── StateCodec.scala      # StateEncoder, StateDecoder, serialize/deserialize
```

---

## Running the Examples

Each example has a `@main` entry point and can be run directly via sbt.

### Door — Guard, state-specific extensions, workflow composition

```bash
sbt "runMain statemachine.examples.door.runDoorExample"
```

```
=== Door Example ===

Opened door. Open since: 2026-03-28T17:29:07.655585Z
Closed door. Data: Map()
Locked door.
Unlocked door.

--- Guarded transition (door free) ---
Guard passed. Open since: 2026-03-28T17:29:07.657377Z
--- Guarded transition (door blocked) ---
Guard failed: Door is blocked

--- Workflow composition: Closed → Open → Closed → Locked ---
Final state type: StateMachine[Locked] ✅
```

### Order Lifecycle — union-type cancel, refund

```bash
sbt "runMain statemachine.examples.order.runOrderExample"
```

```
=== Order Lifecycle Example ===

--- Happy path: Pending → Confirmed → Shipped → Delivered → Refunded ---
Was refunded: true

--- Cancel from Pending ---
Cancelled (refunded: false)
--- Cancel from Confirmed ---
Cancelled (refunded: false)

--- Illegal transition (compile-time proof) ---
  // StateMachine[Shipped]().transition(Cancel)
  // ❌ compile error: No given instance of type Transition[Shipped, Cancel.type, ?]
```

### Traffic Light — cyclic automata, emergency reset

```bash
sbt "runMain statemachine.examples.traffic.runTrafficExample"
```

```
=== Traffic Light Example ===

--- Fixed cycle: Red → Green → Yellow → Red ---
Red → Green → Yellow → Red ✅

--- Emergency reset from Green ---
emergencyReset flag: Some(true)

--- Emergency reset from Yellow ---
emergencyReset flag: Some(true)

--- Illegal transition (compile-time proof) ---
  // StateMachine[Red]().transition(Reset)
  // ❌ compile error: No given instance of type Transition[Red, Reset.type, ?]
```

---

## Running the Tests

```bash
sbt test
```

The test suite includes:
- Happy-path transition chains
- Guard pass/fail behaviour
- `StateListener` notification
- Serialisation round-trips and error cases
- **Compile-time rejection proofs** — `typeCheckErrors` asserts that illegal transitions are compiler errors

---

## Limitations

1. **Serialisation is the only runtime risk.** The `_state` discriminator and `Either`-based API minimise it, but you are responsible for writing correct `StateDecoder` instances.

2. **`data: Map[String, Any]` is untyped.** State-specific extensions cast at the call site (`asInstanceOf`). This is safe as long as transitions populate data consistently, but it is not verified by the compiler.

3. **No `given` dispatch for unknown states at runtime.** If you deserialise and need to dispatch across multiple possible states, you need your own discriminator switch. A future `StateRegistry` abstraction could automate this.
