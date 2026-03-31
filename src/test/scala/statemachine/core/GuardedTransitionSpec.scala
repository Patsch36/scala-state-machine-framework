package statemachine.core

import munit.FunSuite
import statemachine.examples.door.*
import statemachine.examples.door.DoorGuardedTransitions.given

class GuardedTransitionSpec extends FunSuite:

  test("Unblocked door: guard passes, returns Right(Open)"):
    val door   = StateMachine[Closed]()
    val result = door.guardedTransition(OpenDoor)
    assert(result.isRight)
    result match
      case Right(opened) => assert(opened.data.contains("openSince"))
      case Left(err)     => fail(s"Expected Right but got Left($err)")

  test("Blocked door: guard fails, returns Left(GuardFailed)"):
    val blockedDoor = StateMachine[Closed](Map("blocked" -> true))
    val result      = blockedDoor.guardedTransition(OpenDoor)
    assert(result.isLeft)
    result match
      case Left(TransitionError.GuardFailed(reason)) =>
        assert(reason.nonEmpty)
      case other => fail(s"Expected Left(GuardFailed) but got $other")

  test("Guard result carries meaningful error message"):
    val blocked = StateMachine[Closed](Map("blocked" -> true))
    val Left(TransitionError.GuardFailed(reason)) = blocked.guardedTransition(OpenDoor): @unchecked
    assertNoDiff(reason, "Door is blocked")

  test("Guard allows transition when blocked flag is absent"):
    val door   = StateMachine[Closed](Map("someOtherKey" -> "value"))
    val result = door.guardedTransition(OpenDoor)
    assert(result.isRight)

  test("Guard allows transition when blocked is false"):
    val door   = StateMachine[Closed](Map("blocked" -> false))
    val result = door.guardedTransition(OpenDoor)
    assert(result.isRight)

  test("StateListener is notified on successful guarded transition"):
    var observed = false
    given StateListener[Closed, Open] with
      def onTransition(from: StateMachine[Closed], to: StateMachine[Open]): Unit =
        observed = true

    val door = StateMachine[Closed]()
    door.guardedTransition(OpenDoor)
    assert(observed)

  test("StateListener is NOT notified when guard fails"):
    var observed = false
    given StateListener[Closed, Open] with
      def onTransition(from: StateMachine[Closed], to: StateMachine[Open]): Unit =
        observed = true

    val blocked = StateMachine[Closed](Map("blocked" -> true))
    blocked.guardedTransition(OpenDoor)
    assert(!observed)
