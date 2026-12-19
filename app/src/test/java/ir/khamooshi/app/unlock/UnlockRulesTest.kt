package ir.khamooshi.app.unlock

import ir.khamooshi.app.unlock.UnlockRules.ReasonCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockRulesTest {
    @Test fun `wait escalates 5, 10, then 20 minutes`() {
        assertEquals(5, UnlockRules.waitMinutes(0))
        assertEquals(10, UnlockRules.waitMinutes(1))
        assertEquals(20, UnlockRules.waitMinutes(2))
        assertEquals(20, UnlockRules.waitMinutes(7))
    }

    @Test fun `arabic and persian ye and kaf are the same`() {
        assertEquals(UnlockRules.normalize("یک کار"), UnlockRules.normalize("يك كار"))
    }

    @Test fun `half-space, space and no space are the same`() {
        val a = UnlockRules.normalize("می‌زنم")
        assertEquals(a, UnlockRules.normalize("می زنم"))
        assertEquals(a, UnlockRules.normalize("میزنم"))
    }

    @Test fun `persian, arabic and latin digits are the same`() {
        val a = UnlockRules.normalize("ساعت ۰۰:۴۸")
        assertEquals(a, UnlockRules.normalize("ساعت 00:48"))
        assertEquals(a, UnlockRules.normalize("ساعت ٠٠:٤٨"))
    }

    @Test fun `typed sentence matches despite typing differences`() {
        val sentence = UnlockRules.sentence("۰۰:۴۸", "شب", "Instagram")
        val typed = "ساعت 00:48 شبه و من دارم از خوابم میزنم كه instagram رو باز كنم"
        assertTrue(UnlockRules.typedMatches(typed, sentence))
        assertFalse(UnlockRules.typedMatches("ساعت 00:49 شبه و من دارم از خوابم میزنم که instagram رو باز کنم", sentence))
        assertFalse(UnlockRules.typedMatches("", sentence))
    }

    @Test fun `reason must be at least 40 characters`() {
        assertTrue(UnlockRules.checkReason("کوتاهه", emptySet()) is ReasonCheck.TooShort)
    }

    @Test fun `repeated characters are rejected`() {
        assertEquals(ReasonCheck.Repetitive, UnlockRules.checkReason("ه".repeat(50), emptySet()))
        assertEquals(ReasonCheck.Repetitive, UnlockRules.checkReason("سلام ".repeat(12), emptySet()))
        assertEquals(ReasonCheck.Repetitive, UnlockRules.checkReason("باید جواب بدم هههههههههه خیلی مهمه واقعا مهمه", emptySet()))
    }

    @Test fun `same reason as before is rejected, typing differences included`() {
        val reason = "مشتری آدرس ارسال رو دایرکت داده و پیک دم در منتظره"
        val previous = setOf(UnlockRules.normalize(reason))
        assertEquals(ReasonCheck.Ok, UnlockRules.checkReason(reason, emptySet()))
        assertEquals(ReasonCheck.SameAsBefore, UnlockRules.checkReason(reason.replace('ی', 'ي'), previous))
    }

    @Test fun `a shorter base wait doubles the same way`() {
        assertEquals(2, UnlockRules.waitMinutes(0, base = 2))
        assertEquals(4, UnlockRules.waitMinutes(1, base = 2))
        assertEquals(8, UnlockRules.waitMinutes(3, base = 2))
        assertEquals(1, UnlockRules.waitMinutes(0, base = 0))
    }
}
