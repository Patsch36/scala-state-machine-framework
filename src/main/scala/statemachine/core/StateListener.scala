package statemachine.core

/** Optional observer that is notified whenever a transition completes.
  *
  * A no-op instance lives in the companion object and is resolved
  * automatically by the compiler whenever no explicit listener is in scope,
  * so callers do not need to provide one unless they actually want to observe.
  *
  * Example — log every transition:
  * {{{
  * given StateListener[Closed, Open] with
  *   def onTransition(from: StateMachine[Closed], to: StateMachine[Open]): Unit =
  *     println(s"door opened, data=${to.data}")
  * }}}
  */
trait StateListener[S <: State, To <: State]:
  def onTransition(from: StateMachine[S], to: StateMachine[To]): Unit

object StateListener:
  /** Low-priority default resolved when no explicit listener is in scope. */
  given noopListener[S <: State, To <: State]: StateListener[S, To] with
    def onTransition(from: StateMachine[S], to: StateMachine[To]): Unit = ()
