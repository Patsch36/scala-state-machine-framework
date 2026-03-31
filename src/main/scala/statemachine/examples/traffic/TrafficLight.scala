package statemachine.examples.traffic

import statemachine.core.*

// ── States ────────────────────────────────────────────────────────────────────

sealed trait TrafficState extends State
sealed trait Red          extends TrafficState
sealed trait Yellow       extends TrafficState
sealed trait Green        extends TrafficState

// ── Events ────────────────────────────────────────────────────────────────────

/** A single `Tick` advances the light through its fixed cycle. */
case object Tick

/** An emergency `Reset` brings the light back to `Red` from any active state.
  * Demonstrated with a union type bound: valid from `Green | Yellow`.
  */
case object Reset

// ── Transitions ───────────────────────────────────────────────────────────────

object TrafficTransitions:
  /** Fixed cycle: Red → Green → Yellow → Red */
  given Transition[Red, Tick.type, Green] with
    def apply(m: StateMachine[Red], e: Tick.type): StateMachine[Green] =
      StateMachine[Green](m.data)

  given Transition[Green, Tick.type, Yellow] with
    def apply(m: StateMachine[Green], e: Tick.type): StateMachine[Yellow] =
      StateMachine[Yellow](m.data)

  given Transition[Yellow, Tick.type, Red] with
    def apply(m: StateMachine[Yellow], e: Tick.type): StateMachine[Red] =
      StateMachine[Red](m.data)

  /** Union-type upper bound: Reset is valid from `Green | Yellow`.
    *
    * A single `given` parameterised by `S <: (Green | Yellow)` covers both
    * states without duplication. Attempting `red.transition(Reset)` is a
    * compile error.
    */
  given [S <: (Green | Yellow)]: Transition[S, Reset.type, Red] with
    def apply(m: StateMachine[S], e: Reset.type): StateMachine[Red] =
      StateMachine[Red](m.data + ("emergencyReset" -> true))

  // NOTE: No Transition[Red, Reset.type, Red] — resetting from Red is a no-op
  // that the type system forbids to avoid silent bugs.

// ── Runnable demo ─────────────────────────────────────────────────────────────

@main def runTrafficExample(): Unit =
  import TrafficTransitions.given

  println("=== Traffic Light Example ===\n")

  // Full cycle
  println("--- Fixed cycle: Red → Green → Yellow → Red ---")
  val red1   = StateMachine[Red]()
  val green  = red1.transition(Tick)
  val yellow = green.transition(Tick)
  val red2   = yellow.transition(Tick)
  println("Red → Green → Yellow → Red ✅")

  // Emergency reset
  println("\n--- Emergency reset from Green ---")
  val afterReset = StateMachine[Red]().transition(Tick).transition(Reset)
  println(s"emergencyReset flag: ${afterReset.data.get("emergencyReset")}")

  println("\n--- Emergency reset from Yellow ---")
  val afterReset2 = StateMachine[Red]().transition(Tick).transition(Tick).transition(Reset)
  println(s"emergencyReset flag: ${afterReset2.data.get("emergencyReset")}")

  // Illegal: Reset from Red → compile error (commented out as proof)
  println("\n--- Illegal transition (compile-time proof) ---")
  println("  // StateMachine[Red]().transition(Reset)")
  println("  // ❌ compile error: No given instance of type Transition[Red, Reset.type, ?]")
