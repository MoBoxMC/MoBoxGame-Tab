package org.moboxmc.MoBoxGame.Tab.Util;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 传统颜色文本测试。
 */
public class LegacyTextTest {
    @Test
    public void translatesAmpersandColors() {
        assertEquals("\u00A7aHello \u00A7lWorld",LegacyText.translate("&aHello &lWorld"));
    }

    @Test
    public void visibleLengthIgnoresColors() {
        assertEquals(5,LegacyText.visibleLength("\u00A7aHello"));
        assertEquals(11,LegacyText.visibleLength("Hello World"));
    }

    @Test
    public void trimVisibleKeepsColorCodes() {
        assertEquals("\u00A7aABC",LegacyText.trimVisible("\u00A7aABCDEF",3));
        assertEquals(3,LegacyText.visibleLength(LegacyText.trimVisible("\u00A7aABCDEF",3)));
    }

    @Test
    public void blankDetectionIgnoresOnlyColors() {
        assertTrue(LegacyText.isBlank("\u00A7r  "));
        assertFalse(LegacyText.isBlank("\u00A7r x "));
        assertEquals(" \n&aA",LegacyText.normalizeBlankLines(Arrays.asList("","&aA")," "));
    }
}