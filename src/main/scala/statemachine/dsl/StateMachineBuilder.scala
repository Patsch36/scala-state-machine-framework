package statemachine.dsl

import statemachine.core.{State, StateMachine}

/** Fluent builder for constructing the initial [[StateMachine]] with seed data.
  *
  * Useful when a state machine needs to start with pre-populated context
  * (e.g. entity IDs, timestamps) that would otherwise require constructing
  * a raw `Map` at the call site.
  *
  * {{{
  * val order = StateMachineBuilder[Pending]
  *   .withData("orderId", "ORD-001")
  *   .withData("customerId", "CUST-42")
  *   .build
  * }}}
  */
final class StateMachineBuilder[S <: State] private (
    private val data: Map[String, Any]
):
  def withData(key: String, value: Any): StateMachineBuilder[S] =
    new StateMachineBuilder[S](data + (key -> value))

  def build: StateMachine[S] = StateMachine[S](data)

object StateMachineBuilder:
  def apply[S <: State]: StateMachineBuilder[S] =
    new StateMachineBuilder[S](Map.empty)
