package org.moboxmc.MoBoxGame.Tab.Util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * 聊天组件 JSON 转义测试。
 */
public class LegacyJsonTest {
    @Test
    public void escapesQuoteBackslashAndNewline() {
        assertEquals("{\"text\":\"A\\\"B\\\\C\\nD\"}",LegacyJson.text("A\"B\\C\nD"));
    }

    @Test
    public void keepsSectionColorAndUnicode() {
        assertEquals("{\"text\":\"\u00A7b\u58A8\u76D2\"}",LegacyJson.text("\u00A7b\u58A8\u76D2"));
    }
}