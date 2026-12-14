package app.signsetu

import app.signsetu.export.isShapedScript
import app.signsetu.export.visualOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The report's hidden text is written left to right as the page shows it, so a reader's own reordering gives the words back. */
class PdfTextLayerTest {

    @Test
    fun leftToRightTextIsLeftAsItIs() {
        assertEquals("क्षमा कीजिए", visualOrder("क्षमा कीजिए"))
        assertEquals("Answer: हाँ", visualOrder("Answer: हाँ"))
    }

    @Test
    fun rightToLeftWordsAreReversedAndPlacedAsShown() {
        assertEquals("ینا", visualOrder("انی"))
        // An Urdu line with a number: the digits keep their order, the words around them flip.
        assertEquals("12 یناپ", visualOrder("پانی 12"))
    }

    @Test
    fun onlyShapedScriptsAreDrawnAsOutlines() {
        assertTrue("क्ष".all(::isShapedScript))
        assertTrue("پانی".all(::isShapedScript))
        assertTrue("தண்ணீர்".all(::isShapedScript))
        assertFalse("SHA-256 05:39 é".any(::isShapedScript))
    }
}
