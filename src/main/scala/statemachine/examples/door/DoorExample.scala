package statemachine.examples.door

import statemachine.core.*
import java.time.Instant

// ── States ────────────────────────────────────────────────────────────────────

sealed trait DoorState extends State
sealed trait Closed    extends DoorState
sealed trait Open      extends DoorState
sealed trait Locked    extends DoorState

// ── Events ────────────────────────────────────────────────────────────────────

case object OpenDoor
case object CloseDoor
case object LockDoor
case object UnlockDoor

// ── Infallible transitions ────────────────────────────────────────────────────

object DoorTransitions:
  /** Closed → Open (infallible, no guard) */
  given Transition[Closed, OpenDoor.type, Open] with
    def apply(m: StateMachine[Closed], e: OpenDoor.type): StateMachine[Open] =
      StateMachine[Open](m.data + ("openSince" -> Instant.now()))

  /** Open → Closed */
  given Transition[Open, CloseDoor.type, Closed] with
    def apply(m: StateMachine[Open], e: CloseDoor.type): StateMachine[Closed] =
      StateMachine[Closed](m.data - "openSince")

  /** Closed → Locked (lock without opening) */
  given Transition[Closed, LockDoor.type, Locked] with
    def apply(m: StateMachine[Closed], e: LockDoor.type): StateMachine[Locked] =
      StateMachine[Locked](m.data)

  /** Locked → Closed */
  given Transition[Locked, UnlockDoor.type, Closed] with
    def apply(m: StateMachine[Locked], e: UnlockDoor.type): StateMachine[Closed] =
      StateMachine[Closed](m.data)

  // NOTE: There is intentionally no Transition[Open, LockDoor.type, Locked].
  // Attempting `openDoor.transition(LockDoor)` is a compile error:
  //   "No given instance of type Transition[Open, LockDoor.type, ?]"

// ── Guarded transition ────────────────────────────────────────────────────────

/** Guarded variant: the door can only be opened if it is not physically blocked.
  * Use `guardedTransition` instead of `transition` to get the `Either` result.
  */
object DoorGuardedTransitions:
  given GuardedTransition[Closed, OpenDoor.type, Open] with
    def guard(m: StateMachine[Closed], e: OpenDoor.type): Boolean =
      !m.data.get("blocked").contains(true)

    def apply(
        m: StateMachine[Closed],
        e: OpenDoor.type
    ): Either[TransitionError, StateMachine[Open]] =
      if guard(m, e) then
        Right(StateMachine[Open](m.data + ("openSince" -> Instant.now())))
      else
        Left(TransitionError.GuardFailed("Door is blocked"))

// ── State-specific extensions ─────────────────────────────────────────────────

/** Only available when the door is `Open`. Accessing this on `StateMachine[Closed]`
  * is a compile error.
  */
extension (machine: StateMachine[Open])
  def openSince: Instant = machine.data("openSince").asInstanceOf[Instant]

// ── Runnable demo ─────────────────────────────────────────────────────────────

@main def runDoorExample(): Unit =
  import DoorTransitions.given
  import DoorGuardedTransitions.given

  println("=== Door Example ===\n")

  // Happy path
  val door   = StateMachine[Closed]()
  val opened = door.transition(OpenDoor)
  println(s"Opened door. Open since: ${opened.openSince}")

  val closed = opened.transition(CloseDoor)
  println(s"Closed door. Data: ${closed.data}")

  val locked = closed.transition(LockDoor)
  println(s"Locked door.")

  val unlocked = locked.transition(UnlockDoor)
  println(s"Unlocked door.\n")

  // Guarded transition — door free
  println("--- Guarded transition (door free) ---")
  StateMachine[Closed]().guardedTransition(OpenDoor) match
    case Right(o) => println(s"Guard passed. Open since: ${o.openSince}")
    case Left(e)  => println(s"Guard failed: $e")

  // Guarded transition — door blocked
  println("--- Guarded transition (door blocked) ---")
  StateMachine[Closed](Map("blocked" -> true)).guardedTransition(OpenDoor) match
    case Right(o) => println(s"Guard passed.")
    case Left(TransitionError.GuardFailed(reason)) => println(s"Guard failed: $reason")
    case Left(e)  => println(s"Error: $e")

  // Workflow composition
  println("\n--- Workflow composition: Closed → Open → Closed → Locked ---")
  val result: StateMachine[Locked] =
    StateMachine[Closed]()
      .transition(OpenDoor)
      .transition(CloseDoor)
      .transition(LockDoor)
  println(s"Final state type: StateMachine[Locked] ✅")
