package org.moboxmc.MoBoxGame.Tab.Util;

import java.util.List;

/**
 * 1.8 传统颜色文本工具。
 */
public final class LegacyText {
    private LegacyText() {
    }

    public static String translate(String text) {
        if (text == null || text.indexOf('&') < 0) {
            return text == null ? "" : text;
        }
        char[] chars = text.toCharArray();
        for (int i = 0; i + 1 < chars.length; i++) {
            if (chars[i] == '&' && isColorCode(chars[i + 1])) {
                chars[i] = '\u00A7';
            }
        }
        return new String(chars);
    }

    public static int visibleLength(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == '\u00A7' && i + 1 < text.length()) {
                i++;
                continue;
            }
            count++;
        }
        return count;
    }

    public static String trimVisible(String text,int maxVisible) {
        if (text == null || text.isEmpty() || maxVisible <= 0) {
            return "";
        }
        if (visibleLength(text) <= maxVisible) {
            return text;
        }
        StringBuilder builder = new StringBuilder(text.length());
        int visible = 0;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == '\u00A7' && i + 1 < text.length()) {
                builder.append(current);
                builder.append(text.charAt(++i));
                continue;
            }
            if (visible >= maxVisible) {
                break;
            }
            builder.append(current);
            visible++;
        }
        return builder.toString();
    }

    public static String normalizeBlankLines(List<String> lines,String blankLine) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            String value = line == null ? "" : line;
            builder.append(isBlank(value) ? blankLine : value);
        }
        return builder.toString();
    }

    public static boolean isBlank(String text) {
        if (text == null || text.isEmpty()) {
            return true;
        }
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == '\u00A7' && i + 1 < text.length()) {
                i++;
                continue;
            }
            if (!Character.isWhitespace(current)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isColorCode(char code) {
        return (code >= '0' && code <= '9')
                || (code >= 'a' && code <= 'f')
                || (code >= 'A' && code <= 'F')
                || (code >= 'k' && code <= 'o')
                || (code >= 'K' && code <= 'O')
                || code == 'r' || code == 'R';
    }
}