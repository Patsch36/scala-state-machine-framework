package statemachine.core

/** All errors that can occur at runtime within the framework.
  *
  * Structural transition errors (wrong state) do not appear here because they
  * are eliminated at compile-time. The only residual runtime failures are
  * guard evaluation and serialisation, both of which are captured in this ADT.
  */
sealed trait TransitionError

object TransitionError:
  /** A guard condition evaluated to `false`, blocking the transition. */
  final case class GuardFailed(reason: String) extends TransitionError

  /** Serialised state could not be decoded (unknown discriminator, missing
    * fields, type mismatch, etc.).
    */
  final case class DecodeError(message: String) extends TransitionError
