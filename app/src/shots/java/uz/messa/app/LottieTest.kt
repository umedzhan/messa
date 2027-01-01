package uz.messa.app

import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.messa.app.ui.media.safeLottie

/** Buzuq stiker ilovani yiqitmasligi kerak. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LottieTest {
    private fun pre(ref: String?) = """{"ty":0,"nm":"a","ind":1,"ip":0,"op":60,"st":0,"w":10,"h":10,"ks":{}${ref?.let { ",\"refId\":\"$it\"" }.orEmpty()}}"""
    private fun doc(layers: String, assets: String? = null) = """{"v":"5.5.2","fr":60,"ip":0,"op":60,"w":512,"h":512,${assets?.let { "\"assets\":[$it]," }.orEmpty()}"layers":[$layers]}"""
    private fun open(json: String) { LottieDrawable().setComposition(LottieCompositionFactory.fromJsonStringSync(json, null).let { r -> assertNull(r.exception); r.value!! }) }

    @Test fun missingPart() {
        for (bad in listOf(doc(pre("yoq")), doc(pre(null)), doc(pre("a"), """{"id":"a","layers":[${pre("b\$1")}]}"""), doc(pre("img"), """{"id":"img","w":1,"h":1,"u":"","p":"x.png"}"""))) {
            assertThrows(NullPointerException::class.java) { open(bad) } // Lottie'ning o'zi yiqiladi
            open(safeLottie(bad)!!)
        }
    }

    @Test fun loop() {
        assertNull(safeLottie(doc(pre("a"), """{"id":"a","layers":[${pre("b")}]},{"id":"b","layers":[${pre("a")}]}""")))
    }

    @Test fun goodStaysSame() {
        val ok = doc(pre("a") + "," + pre("a"), """{"id":"a","layers":[${pre("b")}]},{"id":"b","layers":[]}""")
        assertEquals(ok, safeLottie(ok)); open(ok)
        assertEquals("{buzuq", safeLottie("{buzuq"))
        assertNotNull(safeLottie(doc("")))
    }
}
