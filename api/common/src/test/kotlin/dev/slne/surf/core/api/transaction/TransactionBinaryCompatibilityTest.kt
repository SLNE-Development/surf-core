package dev.slne.surf.core.api.transaction

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.data.TransactionData
import java.lang.reflect.Modifier
import java.math.BigDecimal
import java.util.*
import kotlin.coroutines.Continuation
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow

/**
 * Plugins compiled against surf-core 3.0.x link against these exact JVM signatures of the
 * immediate bookings (before `identifier` was added). Removing them breaks those plugins at
 * runtime with NoSuchMethodError, e.g. `TransactionCapability.withdraw$default(...)` in surf-protect.
 */
class TransactionBinaryCompatibilityTest {

    private val bool = Boolean::class.javaPrimitiveType!!
    private val int = Int::class.javaPrimitiveType!!
    private val data = Array<TransactionData>::class.java
    private val set = Set::class.java
    private val continuation = Continuation::class.java

    private val apiDeposit = arrayOf(
        Account::class.java, UUID::class.java, BigDecimal::class.java, Currency::class.java,
        bool, data, bool
    )
    private val apiTransfer = arrayOf(
        UUID::class.java, Account::class.java, BigDecimal::class.java, Currency::class.java,
        Account::class.java, bool, bool, set, set, bool
    )
    private val capabilityDeposit = arrayOf(BigDecimal::class.java, Currency::class.java, bool, data, bool)
    private val capabilityTransfer = arrayOf(
        BigDecimal::class.java, Currency::class.java, Account::class.java, bool, bool, set, set, bool
    )

    @Test
    fun `SurfTransactionApi keeps the 3_0 booking signatures`() {
        assertSignatures(SurfTransactionApi::class.java, "deposit", apiDeposit)
        assertSignatures(SurfTransactionApi::class.java, "withdraw", apiDeposit)
        assertSignatures(SurfTransactionApi::class.java, "transfer", apiTransfer)
    }

    @Test
    fun `the SurfTransactionApi companion still answers the 3_0 booking signatures`() {
        val companion = SurfTransactionApi.Companion::class.java
        for ((name, parameters) in listOf("deposit" to apiDeposit, "withdraw" to apiDeposit, "transfer" to apiTransfer)) {
            assertDoesNotThrow({ "$name on the companion" }) {
                companion.getMethod(name, *parameters, continuation)
            }
        }
    }

    @Test
    fun `TransactionCapability keeps the 3_0 booking signatures`() {
        assertSignatures(TransactionCapability::class.java, "deposit", capabilityDeposit)
        assertSignatures(TransactionCapability::class.java, "withdraw", capabilityDeposit)
        assertSignatures(TransactionCapability::class.java, "transfer", capabilityTransfer)
    }

    /** The method itself and the static `$default` bridge callers use when they omit arguments. */
    private fun assertSignatures(type: Class<*>, name: String, parameters: Array<Class<*>>) {
        val method = assertDoesNotThrow({ "$type.$name" }) {
            type.getMethod(name, *parameters, continuation)
        }
        assertTrue(method.isDefault, "$type.$name must have a body so implementations need not provide it")

        val bridge = assertDoesNotThrow({ "$type.$name\$default" }) {
            type.getDeclaredMethod("$name\$default", type, *parameters, continuation, int, Any::class.java)
        }
        assertTrue(Modifier.isStatic(bridge.modifiers), "$type.$name\$default must be static")
    }
}
