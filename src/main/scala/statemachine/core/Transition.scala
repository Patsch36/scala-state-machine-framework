package statemachine.core

/** Typeclass that witnesses a legal, infallible transition from state `From`
  * to state `To` via event `Event`.
  *
  * Provide a `given` instance for every allowed transition. The absence of a
  * `given` is the rejection mechanism — the compiler cannot resolve the
  * implicit and the code does not compile.
  *
  * {{{
  * given Transition[Closed, OpenDoor.type, Open] with
  *   def apply(m: StateMachine[Closed], _: OpenDoor.type): StateMachine[Open] =
  *     StateMachine[Open](m.data + ("openSince" -> Instant.now()))
  * }}}
  */
trait Transition[From <: State, Event, To <: State]:
  def apply(machine: StateMachine[From], event: Event): StateMachine[To]

/** Typeclass for transitions that carry a runtime guard condition.
  *
  * Unlike [[Transition]], the result is wrapped in `Either` so that a failed
  * guard is surfaced as a typed value rather than an exception. The structural
  * legality of the transition (From → To) is still verified at compile-time;
  * only the guard evaluation happens at runtime.
  *
  * {{{
  * given GuardedTransition[Closed, OpenDoor.type, Open] with
  *   def guard(m: StateMachine[Closed], e: OpenDoor.type): Boolean =
  *     !m.data.get("blocked").contains(true)
  *   def apply(m, e) =
  *     if guard(m, e) then Right(StateMachine[Open](m.data + ("openSince" -> Instant.now())))
  *     else Left(TransitionError.GuardFailed("Door is blocked"))
  * }}}
  */
trait GuardedTransition[From <: State, Event, To <: State]:
  def guard(machine: StateMachine[From], event: Event): Boolean
  def apply(
      machine: StateMachine[From],
      event: Event
  ): Either[TransitionError, StateMachine[To]]

extension [S <: State](machine: StateMachine[S])
  /** Perform an infallible transition. Requires a `given Transition[S, E, To]`
    * to be in scope; the compiler rejects calls for which no such instance
    * exists.
    *
    * An optional `StateListener` is notified after the transition completes.
    * If none is provided the no-op listener from [[StateListener]] is used.
    */
  def transition[E, To <: State](event: E)(using
      t: Transition[S, E, To],
      listener: StateListener[S, To]
  ): StateMachine[To] =
    val next = t(machine, event)
    listener.onTransition(machine, next)
    next

  /** Perform a guarded transition. Returns `Right(newState)` on success or
    * `Left(TransitionError.GuardFailed(...))` when the guard rejects the event.
    *
    * Structural legality (From → To) is still checked at compile-time.
    */
  def guardedTransition[E, To <: State](event: E)(using
      t: GuardedTransition[S, E, To],
      listener: StateListener[S, To]
  ): Either[TransitionError, StateMachine[To]] =
    t(machine, event).map: next =>
      listener.onTransition(machine, next)
      next
