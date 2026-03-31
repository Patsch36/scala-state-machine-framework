package statemachine.serialization

import ujson.{Obj, Value}
import statemachine.core.{State, StateMachine, TransitionError}

/** Encodes a `StateMachine[S]` to a JSON object.
  *
  * Implementors must provide a unique `stateTag` string that acts as a
  * discriminator field (`"_state"`) in the serialised form, allowing the
  * decoder to reject payloads destined for a different state.
  */
trait StateEncoder[S <: State]:
  def stateTag: String

  /** Encode the machine's payload into a JSON object.
    * The `_state` discriminator is injected by [[StateCodec.serialize]] — do
    * not include it here.
    */
  def encode(machine: StateMachine[S]): Obj

/** Decodes a JSON payload into a `StateMachine[S]`.
  *
  * The `_state` discriminator is verified by [[StateCodec.deserialize]] before
  * `decode` is called, so implementations may assume the tag already matches.
  */
trait StateDecoder[S <: State]:
  def stateTag: String

  /** Decode the JSON payload (including the `_state` field) into a machine.
    * Must return `Left(DecodeError(...))` on any failure — never throw or cast
    * unsafely.
    */
  def decode(json: Value): Either[TransitionError.DecodeError, StateMachine[S]]

object StateCodec:
  /** Serialise a `StateMachine[S]` to a JSON string.
    * The `_state` discriminator is injected automatically.
    */
  def serialize[S <: State](
      machine: StateMachine[S]
  )(using encoder: StateEncoder[S]): String =
    val obj = encoder.encode(machine)
    obj("_state") = encoder.stateTag
    ujson.write(obj)

  /** Deserialise a JSON string into a `StateMachine[S]`.
    *
    * Returns `Left(DecodeError)` if:
    *   - The JSON is malformed
    *   - The `_state` discriminator does not match the expected tag
    *   - The decoder reports a field-level error
    *
    * Never throws or performs unsafe casts.
    */
  def deserialize[S <: State](raw: String)(using
      decoder: StateDecoder[S]
  ): Either[TransitionError.DecodeError, StateMachine[S]] =
    try
      val json = ujson.read(raw)
      val tag =
        try json("_state").str
        catch
          case _: Exception =>
            return Left(TransitionError.DecodeError("Missing or non-string '_state' field"))
      if tag != decoder.stateTag then
        Left(
          TransitionError.DecodeError(
            s"State mismatch: expected '${decoder.stateTag}', got '$tag'"
          )
        )
      else decoder.decode(json)
    catch
      case e: Exception =>
        Left(TransitionError.DecodeError(s"JSON parse error: ${e.getMessage}"))
