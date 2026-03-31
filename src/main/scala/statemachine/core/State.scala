package statemachine.core

/** Base phantom type for all states.
  *
  * Concrete state traits extend this but carry no runtime data — they exist
  * only as type-level markers. The compiler uses them to enforce which
  * transitions are legal at compile-time.
  *
  * Not sealed itself so that user-defined state hierarchies can live in their
  * own files. Each user-defined intermediate trait (e.g. `DoorState`) should
  * be `sealed` to get exhaustiveness checking within its own hierarchy.
  */
trait State

/** A state machine parameterised by its current state `S`.
  *
  * The constructor is private so callers can never forge a `StateMachine[S]`
  * directly. The only legal ways to obtain one are:
  *   - `StateMachine[S]()` / `StateMachine[S](data)` via the companion factory
  *   - Receiving one from a [[Transition]] or [[GuardedTransition]]
  *
  * Internal `data` is intentionally untyped (`Map[String, Any]`) so that the
  * phantom-type layer stays clean. State-specific accessors should be exposed
  * via extension methods that are only in scope for the correct phantom type
  * (see e.g. `openSince` in the door example).
  */
final class StateMachine[S <: State] private[core] (
    private[statemachine] val data: Map[String, Any]
)

object StateMachine:
  def apply[S <: State](): StateMachine[S] =
    new StateMachine[S](Map.empty)

  def apply[S <: State](data: Map[String, Any]): StateMachine[S] =
    new StateMachine[S](data)
