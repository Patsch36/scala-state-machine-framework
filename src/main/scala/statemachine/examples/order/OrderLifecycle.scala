package statemachine.examples.order

import statemachine.core.*

// ── States ────────────────────────────────────────────────────────────────────

sealed trait OrderState  extends State
sealed trait Pending     extends OrderState
sealed trait Confirmed   extends OrderState
sealed trait Shipped     extends OrderState
sealed trait Delivered   extends OrderState
sealed trait Cancelled   extends OrderState

// ── Events ────────────────────────────────────────────────────────────────────

case object Confirm
case object Ship
case object Deliver
case object Cancel
case object Refund

// ── Transitions ───────────────────────────────────────────────────────────────

object OrderTransitions:
  given Transition[Pending, Confirm.type, Confirmed] with
    def apply(m: StateMachine[Pending], e: Confirm.type): StateMachine[Confirmed] =
      StateMachine[Confirmed](m.data)

  given Transition[Confirmed, Ship.type, Shipped] with
    def apply(m: StateMachine[Confirmed], e: Ship.type): StateMachine[Shipped] =
      StateMachine[Shipped](m.data)

  given Transition[Shipped, Deliver.type, Delivered] with
    def apply(m: StateMachine[Shipped], e: Deliver.type): StateMachine[Delivered] =
      StateMachine[Delivered](m.data)

  /** Cancel is valid from `Pending | Confirmed` — union type as upper bound.
    *
    * This single `given` covers both states. Attempting to cancel a `Shipped`
    * or `Delivered` order is a compile error because no `given` covers those
    * states.
    */
  given [S <: (Pending | Confirmed)]: Transition[S, Cancel.type, Cancelled] with
    def apply(m: StateMachine[S], e: Cancel.type): StateMachine[Cancelled] =
      StateMachine[Cancelled](m.data)

  given Transition[Delivered, Refund.type, Cancelled] with
    def apply(m: StateMachine[Delivered], e: Refund.type): StateMachine[Cancelled] =
      StateMachine[Cancelled](m.data + ("refunded" -> true))

  // NOTE: No Transition[Shipped, Cancel.type, Cancelled] exists.
  // `shippedOrder.transition(Cancel)` → compile error.

// ── State-specific extensions ─────────────────────────────────────────────────

extension (machine: StateMachine[Cancelled])
  def wasRefunded: Boolean = machine.data.get("refunded").contains(true)

// ── Runnable demo ─────────────────────────────────────────────────────────────

@main def runOrderExample(): Unit =
  import OrderTransitions.given

  println("=== Order Lifecycle Example ===\n")

  // Happy path
  println("--- Happy path: Pending → Confirmed → Shipped → Delivered → Refunded ---")
  val refunded =
    StateMachine[Pending]()
      .transition(Confirm)
      .transition(Ship)
      .transition(Deliver)
      .transition(Refund)
  println(s"Was refunded: ${refunded.wasRefunded}")

  // Cancel from Pending
  println("\n--- Cancel from Pending ---")
  val cancelled1 = StateMachine[Pending]().transition(Cancel)
  println(s"Cancelled (refunded: ${cancelled1.wasRefunded})")

  // Cancel from Confirmed
  println("--- Cancel from Confirmed ---")
  val cancelled2 = StateMachine[Pending]().transition(Confirm).transition(Cancel)
  println(s"Cancelled (refunded: ${cancelled2.wasRefunded})")

  // Illegal: cancel from Shipped → compile error (commented out as proof)
  println("\n--- Illegal transition (compile-time proof) ---")
  println("  // StateMachine[Shipped]().transition(Cancel)")
  println("  // ❌ compile error: No given instance of type Transition[Shipped, Cancel.type, ?]")
