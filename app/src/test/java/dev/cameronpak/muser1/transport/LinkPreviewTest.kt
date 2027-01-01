package dev.cameronpak.muser1.transport

import org.junit.Assert.*
import org.junit.Test

class LinkPreviewTest {
    @Test fun aPageNamesItself() {
        val page = LinkPreview.parse("""<head><title>Plain</title><meta content="Tom &amp; Jerry&#39;s" property="og:title"><meta property='og:image' content='/a.jpg?x=1&amp;y=2'><meta property="og:site_name" content="Shop"></head>""", "https://www.shop.com/p/1")!!
        assertEquals("Tom & Jerry's", page.title); assertEquals("Shop", page.site); assertEquals("https://www.shop.com/a.jpg?x=1&y=2", page.image)
    }
    @Test fun aTitleIsEnoughAndNoTitleIsNothing() {
        val page = LinkPreview.parse("<title>\n Hello </title>", "https://www.x.com/")!!
        assertEquals("Hello", page.title); assertEquals("x.com", page.site); assertEquals("", page.image)
        assertNull(LinkPreview.parse("<html></html>", "https://x.com"))
    }
    @Test fun onlyPagesAreLookedUp() {
        assertEquals(listOf("https://a.com/x", "https://b.com/y"), LinkPreview.urls("See https://a.com/x. And [b](https://b.com/y) ![p](https://c.com/z) https://d.com/p.png http://e.com [[r1_link:https://f.com|Open]] https://a.com/x"))
    }
    @Test fun aCardKeepsItsWords() {
        val card = LinkPreview.read(LinkPreview.mark("https://a.com", "Café — ¿qué?", "a.com", "f.img").removePrefix("[[r1_preview:").removeSuffix("]]"))!!
        assertEquals("Café — ¿qué?", card.getString("title")); assertEquals("f.img", card.getString("file"))
    }
    @Test fun aWorkspacePictureIsShownOnce() {
        assertEquals(listOf("sandbox://workspace/a.png"), PictureRefs.tidy(listOf("sandbox://workspace/a.png", "https://x.metaaivm.com/media/raw/workspace/a.png", "workspace/a.png")))
        assertEquals(emptyList<String>(), PictureRefs.from(org.json.JSONObject("""{"link":{"url":"https://a.com/page"},"image":{"url":"https://a.com/x.html"}}""")))
        assertEquals(listOf("https://cdn.a.com/abc"), PictureRefs.from(org.json.JSONObject("""{"image":{"url":"https://cdn.a.com/abc"}}""")))
    }
}
