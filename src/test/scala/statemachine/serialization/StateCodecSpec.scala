package statemachine.serialization

import munit.FunSuite
import statemachine.core.*
import statemachine.examples.door.*
import ujson.Obj

class StateCodecSpec extends FunSuite:

  // ── Codec instances for DoorExample states ────────────────────────────────

  given StateEncoder[Closed] with
    val stateTag = "Closed"
    def encode(m: StateMachine[Closed]): Obj =
      val blocked = m.data.get("blocked").map(_.toString).getOrElse("false")
      ujson.Obj("blocked" -> blocked)

  given StateDecoder[Closed] with
    val stateTag = "Closed"
    def decode(json: ujson.Value): Either[TransitionError.DecodeError, StateMachine[Closed]] =
      try
        val blocked = json.obj.get("blocked").map(_.str.toBoolean).getOrElse(false)
        Right(StateMachine[Closed](Map("blocked" -> blocked)))
      catch
        case e: Exception =>
          Left(TransitionError.DecodeError(s"Failed to decode Closed: ${e.getMessage}"))

  given StateEncoder[Open] with
    val stateTag = "Open"
    def encode(m: StateMachine[Open]): Obj =
      val since = m.data.get("openSince").map(_.toString).getOrElse("")
      ujson.Obj("openSince" -> since)

  given StateDecoder[Open] with
    val stateTag = "Open"
    def decode(json: ujson.Value): Either[TransitionError.DecodeError, StateMachine[Open]] =
      try
        val since = json.obj.get("openSince").map(v => java.time.Instant.parse(v.str))
        val data  = since.map(s => Map[String, Any]("openSince" -> s)).getOrElse(Map.empty)
        Right(StateMachine[Open](data))
      catch
        case e: Exception =>
          Left(TransitionError.DecodeError(s"Failed to decode Open: ${e.getMessage}"))

  // ── Tests ─────────────────────────────────────────────────────────────────

  test("serialize injects _state discriminator"):
    val door = StateMachine[Closed]()
    val json = StateCodec.serialize(door)
    assert(json.contains("\"_state\""))
    assert(json.contains("\"Closed\""))

  test("serialize → deserialize round-trip for Closed"):
    val door         = StateMachine[Closed](Map("blocked" -> false))
    val json         = StateCodec.serialize(door)
    val Right(door2) = StateCodec.deserialize[Closed](json): @unchecked
    assert(door2.data.get("blocked").contains(false))

  test("deserialize with wrong state tag returns Left(DecodeError)"):
    val openDoor = StateMachine[Open](Map.empty)
    val json     = StateCodec.serialize(openDoor) // tag = "Open"
    val result   = StateCodec.deserialize[Closed](json)
    assert(result.isLeft)
    result match
      case Left(TransitionError.DecodeError(msg)) =>
        assert(msg.contains("Open") && msg.contains("Closed"))
      case other => fail(s"Expected Left(DecodeError) but got $other")

  test("deserialize malformed JSON returns Left(DecodeError)"):
    val result = StateCodec.deserialize[Closed]("not valid json {{{")
    assert(result.isLeft)

  test("deserialize missing _state field returns Left(DecodeError)"):
    val result = StateCodec.deserialize[Closed]("""{"blocked":"false"}""")
    assert(result.isLeft)
    result match
      case Left(TransitionError.DecodeError(msg)) =>
        assert(msg.contains("_state"))
      case other => fail(s"Expected Left(DecodeError) but got $other")
