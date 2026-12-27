package com.quantaida.campus.module.portal.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalXssCleanerTest {

    @Test
    void removesScriptAndEventHandlers() {
        String dirty = "<p onclick=\"steal()\">公告</p><script>alert(1)</script><img src=\"/img/a.svg\" onerror=\"alert(2)\">";
        String clean = PortalXssCleaner.clean(dirty);
        assertFalse(clean.contains("<script"));
        assertFalse(clean.toLowerCase().contains("onclick"));
        assertFalse(clean.toLowerCase().contains("onerror"));
        assertTrue(clean.contains("公告"));
        assertTrue(clean.contains("/img/a.svg"));
    }

    @Test
    void blocksJavascriptUrlsAndAddsNoopenerToLinks() {
        String dirty = "<a href=\"javascript:alert(1)\">点我</a><a href=\"https://example.com/a\">外链</a><img src=\"data:image/svg+xml;base64,PHN2Zz4=\">";
        String clean = PortalXssCleaner.clean(dirty);
        assertFalse(clean.toLowerCase().contains("javascript:"));
        assertFalse(clean.toLowerCase().contains("data:image"));
        assertTrue(clean.contains("rel=\"noopener nofollow\""));
        assertTrue(clean.contains("https://example.com/a"));
    }

    @Test
    void keepsSafeFormattingTags() {
        String html = "<h2>标题</h2><p>正文<strong>加粗</strong></p><ul><li>条目</li></ul><table><tr><td colspan=\"2\">单元格</td></tr></table>";
        String clean = PortalXssCleaner.clean(html);
        assertTrue(clean.contains("<h2>标题</h2>"));
        assertTrue(clean.contains("<strong>加粗</strong>"));
        assertTrue(clean.contains("<li>条目</li>"));
        assertTrue(clean.contains("colspan=\"2\""));
    }

    @Test
    void stripsIframeAndStyleBlocks() {
        String dirty = "<style>body{display:none}</style><iframe src=\"https://evil.example\"></iframe><p>保留内容</p>";
        String clean = PortalXssCleaner.clean(dirty);
        assertFalse(clean.contains("iframe"));
        assertFalse(clean.contains("display:none"));
        assertTrue(clean.contains("保留内容"));
    }
}
