package org.moboxmc.MoBoxGame.Tab.Util;

/**
 * 构造 1.8 聊天序列化器可解析的最小 JSON 组件。
 */
public final class LegacyJson {
    private LegacyJson() {
    }

    public static String text(String value) {
        String text = value == null ? "" : value;
        StringBuilder builder = new StringBuilder(text.length() + 24);
        builder.append("{\"text\":\"");
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            switch (current) {
                case '"':
                    builder.append("\\\"");
                    break;
                case '\\':
                    builder.append("\\\\");
                    break;
                case '\n':
                    builder.append("\\n");
                    break;
                case '\r':
                    builder.append("\\r");
                    break;
                case '\t':
                    builder.append("\\t");
                    break;
                case '\b':
                    builder.append("\\b");
                    break;
                case '\f':
                    builder.append("\\f");
                    break;
                default:
                    if (current < 0x20) {
                        builder.append("\\u");
                        String hex = Integer.toHexString(current);
                        for (int padding = hex.length(); padding < 4; padding++) {
                            builder.append('0');
                        }
                        builder.append(hex);
                    } else {
                        builder.append(current);
                    }
                    break;
            }
        }
        builder.append("\"}");
        return builder.toString();
    }
}