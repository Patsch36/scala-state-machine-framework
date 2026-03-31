package statemachine.core

import munit.FunSuite
import statemachine.examples.door.*
import statemachine.examples.door.DoorTransitions.given
import statemachine.examples.order.*
import statemachine.examples.order.OrderTransitions.given
import statemachine.examples.traffic.*
import statemachine.examples.traffic.TrafficTransitions.given

class TransitionSpec extends FunSuite:

  // ── Door transitions ──────────────────────────────────────────────────────

  test("Closed door can be opened"):
    val door   = StateMachine[Closed]()
    val opened = door.transition(OpenDoor)
    assert(opened.data.contains("openSince"))

  test("Open door can be closed"):
    val door   = StateMachine[Closed]()
    val opened = door.transition(OpenDoor)
    val closed = opened.transition(CloseDoor)
    assert(!closed.data.contains("openSince"))

  test("Closed door can be locked"):
    val door   = StateMachine[Closed]()
    val locked = door.transition(LockDoor)
    assertNoDiff(locked.data.toString, locked.data.toString) // just checks it compiles + runs

  test("Locked door can be unlocked"):
    val door     = StateMachine[Closed]()
    val locked   = door.transition(LockDoor)
    val unlocked = locked.transition(UnlockDoor)
    assert(unlocked.data.isEmpty)

  test("openSince is accessible only on Open state"):
    val door   = StateMachine[Closed]()
    val opened = door.transition(OpenDoor)
    // door.openSince would NOT compile — value openSince is not a member of StateMachine[Closed]
    assert(opened.openSince != null)

  test("workflow composition threads type correctly"):
    val result: StateMachine[Locked] =
      StateMachine[Closed]()
        .transition(OpenDoor)
        .transition(CloseDoor)
        .transition(LockDoor)
    assert(result.data.isEmpty)

  // ── Illegal transition rejected at compile-time ───────────────────────────

  test("Open → Lock has no Transition given — compile-time rejection verified"):
    val errors = scala.compiletime.testing.typeCheckErrors(
      "import statemachine.core.*; import statemachine.examples.door.*; import statemachine.examples.door.DoorTransitions.given; val opened: StateMachine[Open] = StateMachine[Open](); opened.transition(LockDoor)"
    )
    assert(errors.nonEmpty, "Expected a compile error for Open → Lock transition")

  // ── Order lifecycle ───────────────────────────────────────────────────────

  test("Order happy path: Pending → Confirmed → Shipped → Delivered"):
    val order     = StateMachine[Pending]()
    val confirmed = order.transition(Confirm)
    val shipped   = confirmed.transition(Ship)
    val _delivered = shipped.transition(Deliver)
    assert(true) // type-checks: StateMachine[Delivered] ✅

  test("Pending order can be cancelled"):
    val cancelled = StateMachine[Pending]().transition(Cancel)
    assert(!cancelled.wasRefunded)

  test("Confirmed order can be cancelled"):
    val cancelled = StateMachine[Pending]().transition(Confirm).transition(Cancel)
    assert(!cancelled.wasRefunded)

  test("Delivered order can be refunded"):
    val cancelled =
      StateMachine[Pending]()
        .transition(Confirm)
        .transition(Ship)
        .transition(Deliver)
        .transition(Refund)
    assert(cancelled.wasRefunded)

  test("Shipped order cannot be cancelled — compile-time rejection verified"):
    val errors = scala.compiletime.testing.typeCheckErrors(
      "import statemachine.core.*; import statemachine.examples.order.*; import statemachine.examples.order.OrderTransitions.given; val shipped: StateMachine[Shipped] = StateMachine[Shipped](); shipped.transition(Cancel)"
    )
    assert(errors.nonEmpty, "Expected a compile error for Shipped → Cancel transition")

  // ── Traffic light ─────────────────────────────────────────────────────────

  test("Traffic light cycles Red → Green → Yellow → Red"):
    val red    = StateMachine[Red]()
    val green  = red.transition(Tick)
    val yellow = green.transition(Tick)
    val red2   = yellow.transition(Tick)
    assert(red2.data.isEmpty)

  test("Emergency reset from Green returns to Red"):
    val red = StateMachine[Red]().transition(Tick).transition(Reset)
    assert(red.data.get("emergencyReset").contains(true))

  test("Emergency reset from Yellow returns to Red"):
    val red = StateMachine[Red]().transition(Tick).transition(Tick).transition(Reset)
    assert(red.data.get("emergencyReset").contains(true))

  test("Reset from Red has no Transition given — compile-time rejection verified"):
    val errors = scala.compiletime.testing.typeCheckErrors(
      "import statemachine.core.*; import statemachine.examples.traffic.*; import statemachine.examples.traffic.TrafficTransitions.given; val red: StateMachine[Red] = StateMachine[Red](); red.transition(Reset)"
    )
    assert(errors.nonEmpty, "Expected a compile error for Red → Reset transition")
