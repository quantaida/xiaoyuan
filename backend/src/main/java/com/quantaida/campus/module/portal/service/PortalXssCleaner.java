package com.quantaida.campus.module.portal.service;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 门户富文本 XSS 白名单清洗：仅保留排版类标签与安全属性，链接强制 noopener nofollow。
 * 入库前清洗一次，门户输出时再清洗一次（双重过滤）。
 */
public final class PortalXssCleaner {
    private static final Set<String> TAGS = Set.of(
            "p", "br", "hr", "strong", "b", "em", "i", "u", "s", "del", "h1", "h2", "h3", "h4", "h5", "h6",
            "ul", "ol", "li", "blockquote", "a", "img", "table", "thead", "tbody", "tfoot", "tr", "th", "td",
            "span", "div", "figure", "figcaption", "pre", "code", "sub", "sup");
    private static final Map<String, Set<String>> ATTRS = Map.of(
            "a", Set.of("href", "title", "target"),
            "img", Set.of("src", "alt", "title", "width", "height"),
            "td", Set.of("colspan", "rowspan"),
            "th", Set.of("colspan", "rowspan"),
            "div", Set.of("class"),
            "p", Set.of("class"),
            "span", Set.of("class"));
    private static final Set<String> VOID_TAGS = Set.of("br", "hr", "img");
    private static final Pattern DANGEROUS_BLOCK = Pattern.compile(
            "(?is)<\\s*(script|style|iframe|object|embed|form|input|button|textarea|select|meta|link|base|svg|math|template|noscript)[^>]*>.*?<\\s*/\\s*\\1\\s*>");
    private static final Pattern DANGEROUS_SELF = Pattern.compile(
            "(?is)<\\s*/?\\s*(script|style|iframe|object|embed|form|input|button|textarea|select|meta|link|base|svg|math|template|noscript)[^>]*>");
    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern TAG = Pattern.compile("(?s)<\\s*(/?)\\s*([a-zA-Z][a-zA-Z0-9]*)((?:\"[^\"]*\"|'[^']*'|[^'\">])*)>");
    private static final Pattern ATTR = Pattern.compile(
            "([a-zA-Z_:][-a-zA-Z0-9_:.]*)\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern SAFE_URL = Pattern.compile(
            "(?i)^(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+|mailto:[\\w.\\-+]+@[\\w.\\-]+|tel:[0-9+\\-]{5,20}|/[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]*|#[\\w\\-._~:/?#@!$&'()*+,;=%]*|[\\w\\-._~:/?#@!$&'()*+,;=%]+)$");

    private PortalXssCleaner() {
    }

    public static String clean(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String s = html;
        // 先去掉危险成对标签（含内容），循环直到稳定，防止嵌套绕过
        for (int i = 0; i < 5; i++) {
            String next = DANGEROUS_BLOCK.matcher(s).replaceAll("");
            if (next.equals(s)) {
                break;
            }
            s = next;
        }
        s = COMMENT.matcher(s).replaceAll("");
        s = DANGEROUS_SELF.matcher(s).replaceAll("");
        Matcher m = TAG.matcher(s);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            out.append(s, last, m.start());
            last = m.end();
            boolean closing = "/".equals(m.group(1));
            String tag = m.group(2).toLowerCase();
            String rawAttrs = m.group(3) == null ? "" : m.group(3);
            if (!TAGS.contains(tag)) {
                continue;
            }
            if (closing) {
                if (!VOID_TAGS.contains(tag)) {
                    out.append("</").append(tag).append(">");
                }
                continue;
            }
            StringBuilder attrs = new StringBuilder();
            Set<String> allowed = ATTRS.get(tag);
            if (allowed != null) {
                Matcher am = ATTR.matcher(rawAttrs);
                while (am.find()) {
                    String name = am.group(1).toLowerCase();
                    String value = am.group(3) != null ? am.group(3) : (am.group(4) != null ? am.group(4) : am.group(5));
                    if (!allowed.contains(name) || value == null) {
                        continue;
                    }
                    value = value.trim();
                    if ("href".equals(name) || "src".equals(name)) {
                        if (!safeUrl(value)) {
                            continue;
                        }
                    }
                    if ("target".equals(name) && !"_blank".equals(value)) {
                        continue;
                    }
                    attrs.append(' ').append(name).append("=\"").append(escapeAttr(value)).append('"');
                }
            }
            if ("a".equals(tag)) {
                attrs.append(" rel=\"noopener nofollow\"");
            }
            out.append('<').append(tag).append(attrs).append('>');
        }
        out.append(s.substring(last));
        return out.toString();
    }

    private static boolean safeUrl(String url) {
        String u = url.replaceAll("[\\u0000-\\u0020]", "");
        if (u.isEmpty() || u.contains("&#") || u.contains("&colon;")) {
            return false;
        }
        // 仅允许 http/https/mailto/tel 协议；其它形如 "javascript:"、"data:"、"vbscript:" 的协议一律拦截
        int colon = u.indexOf(':');
        if (colon > 0) {
            String prefix = u.substring(0, colon);
            if (prefix.matches("[A-Za-z][A-Za-z0-9+.\\-]*")) {
                String lower = u.toLowerCase();
                if (!(lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") || lower.startsWith("tel:"))) {
                    return false;
                }
            }
        }
        return SAFE_URL.matcher(u).matches();
    }

    private static String escapeAttr(String v) {
        return v.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
