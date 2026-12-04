package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.HexFormat
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Authenticates the remote console requests ([ExecuteCommandServerRequest],
 * [ShutdownServerRequest]). Both travel over surf-redis' shared request channel, which anybody
 * with access to Redis can publish on (web interfaces with access to the change bus included), so
 * a request is only carried out when it carries a valid HMAC-SHA256 [RemoteSignature] made with
 * the shared secret [SECRET_ENV].
 *
 * The signature covers the kind of request, the target ([target]: proxy or server, and the name the
 * receivers route on), the payload (command line or
 * shutdown reason), the issue time and a random nonce. A receiver rejects requests older or newer
 * than [MAX_CLOCK_SKEW] and nonces it has seen before, so a captured request cannot be replayed or
 * changed.
 *
 * Without a secret (unset, or shorter than [MIN_SECRET_LENGTH]) nothing is signed or accepted:
 * remote commands and remote shutdowns are off. Every process that sends or receives them (every
 * Paper, Minestom and Velocity server) needs the same value; it is a shared secret, so anybody who
 * can read a server's environment can sign requests too.
 */
object RemoteRequestAuth {
    private val log = logger()

    /** The environment variable holding the shared secret. */
    const val SECRET_ENV = "SURF_CORE_REMOTE_COMMAND_SECRET"

    /** Shorter secrets are ignored (treated as unset). */
    const val MIN_SECRET_LENGTH = 32

    /** How far the issue time of a request may be from the receiver's clock. */
    val MAX_CLOCK_SKEW: Duration = 30.seconds

    private const val ALGORITHM = "HmacSHA256"
    private val random = SecureRandom()
    private val hex = HexFormat.of()

    /** Nonce → issue time of the requests accepted within the last [MAX_CLOCK_SKEW] window. */
    private val seenNonces = ConcurrentHashMap<String, Long>()

    /** The configured secret, or `null` when remote requests are off. Visible for tests. */
    @Volatile
    internal var secret: ByteArray? = readSecret()

    /** Whether a usable secret is configured. */
    val enabled: Boolean get() = secret != null

    private fun readSecret(): ByteArray? {
        val value = System.getenv(SECRET_ENV)?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (value.length < MIN_SECRET_LENGTH) {
            log.atSevere().log(
                "%s is shorter than %d characters and is ignored: remote commands and shutdowns are off",
                SECRET_ENV, MIN_SECRET_LENGTH
            )
            return null
        }
        return value.toByteArray(Charsets.UTF_8)
    }

    /**
     * The signed identity of [server]: its kind and name. Receivers pick the target by name, so the
     * name is what the signature binds (the config uuid is not unique across cloned servers).
     */
    fun target(server: CommonSurfServer): String =
        (if (server is SurfProxyServer) "proxy:" else "server:") + server.name

    /** Signs a request of [kind] to [target] with [payload]; `null` when no secret is configured. */
    fun sign(kind: String, target: String, payload: String, now: Long = System.currentTimeMillis()): RemoteSignature? {
        val key = secret ?: return null
        val nonce = ByteArray(16).also(random::nextBytes).let(hex::formatHex)
        return RemoteSignature(now, nonce, mac(key, kind, target, payload, now, nonce))
    }

    /** The outcome of [verify]. */
    enum class Verdict { VALID, DISABLED, MISSING, EXPIRED, REPLAYED, INVALID }

    /**
     * Checks [signature] of a request of [kind] to [target] with [payload]. A valid nonce is
     * remembered, so the same request is accepted once.
     */
    fun verify(
        kind: String,
        target: String,
        payload: String,
        signature: RemoteSignature?,
        now: Long = System.currentTimeMillis(),
    ): Verdict {
        val key = secret ?: return Verdict.DISABLED
        if (signature == null || signature.nonce.isEmpty() || signature.mac.isEmpty()) return Verdict.MISSING
        if (abs(now - signature.issuedAt) > MAX_CLOCK_SKEW.inWholeMilliseconds) return Verdict.EXPIRED

        val expected = mac(key, kind, target, payload, signature.issuedAt, signature.nonce)
        val matches = MessageDigest.isEqual(
            expected.toByteArray(Charsets.US_ASCII),
            signature.mac.lowercase().toByteArray(Charsets.US_ASCII)
        )
        if (!matches) return Verdict.INVALID

        seenNonces.entries.removeIf { (_, issuedAt) -> abs(now - issuedAt) > 2 * MAX_CLOCK_SKEW.inWholeMilliseconds }
        if (seenNonces.putIfAbsent(signature.nonce, signature.issuedAt) != null) return Verdict.REPLAYED
        return Verdict.VALID
    }

    /** HMAC over the length-prefixed fields, so no two different requests share an input. */
    private fun mac(key: ByteArray, kind: String, target: String, payload: String, issuedAt: Long, nonce: String): String {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(key, ALGORITHM))
        for (field in listOf(kind, target, payload, issuedAt.toString(), nonce)) {
            val bytes = field.toByteArray(Charsets.UTF_8)
            mac.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            mac.update(bytes)
        }
        return hex.formatHex(mac.doFinal())
    }

    /** Forgets the remembered nonces, for tests. */
    internal fun resetForTests(secret: ByteArray?) {
        this.secret = secret
        seenNonces.clear()
    }
}
