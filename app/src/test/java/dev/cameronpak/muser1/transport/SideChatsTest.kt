package dev.cameronpak.muser1.transport

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class SideChatsTest {
    @Test fun rows() {
        val turns = SideChats.turns(JSONArray("""[
          {"seq":2,"payload":{"event_name":"message.assistant","message_id":"a","session_id":"s","segments":[{"blocks":[{"type":"text","text":"hi "},{"type":"text","text":"there"}]}]}},
          {"seq":1,"payload":{"event_name":"message.user","message_id":"u","session_id":"s","display_text":"hello\n[file:x]"}},
          {"seq":3,"payload":{"event_name":"message.user","message_id":"z","session_id":"other","display_text":"nope"}}
        ]"""), "s")
        assertEquals(1, turns.size); assertEquals("hello", turns[0].user); assertEquals("hi there", turns[0].answer)
    }
    @Test fun pics() {
        val turns = SideChats.turns(JSONArray("""[
          {"seq":1,"payload":{"event_name":"message.user","message_id":"u","display_text":"look\n[file: workspace/a b.jpg]"}},
          {"seq":2,"payload":{"event_name":"delta.presentation","id":"p","kind":"image","data":{"images":[{"path":"workspace/out.png"}]}}}
        ]"""), "")
        assertEquals("[[r1_remote:workspace%2Fa+b.jpg]]\nlook", turns[0].user)
        assertEquals("[[r1_remote:workspace%2Fout.png]]", turns[0].answer)
    }
    @Test fun browserTasksAndFilesAreNotPictures() {
        fun task(seq: Int, id: String, state: String) = """{"seq":$seq,"payload":{"event_name":"delta.presentation","message_id":"$id","kind":"browser_task","display_text":"Task $state","data":{"browser_task_id":"t1","latest_tab":{"title":"(19) Shoes","url":"https://www.shop.com/a"},"latest_screenshot":{"url":"sandbox://workspace/s.jpg"}}}}"""
        val turns = SideChats.turns(JSONArray("[" + task(1, "a", "running") + "," + task(2, "b", "done") + """,
          {"seq":3,"payload":{"event_name":"delta.presentation","message_id":"f","kind":"file","display_text":"Notes","fallback_text":"![Notes](sandbox://workspace/n.md)","data":{"file":{"label":"Notes","mime":"text/markdown","path":"sandbox://workspace/n.md","variants":{"original":"https://x.metaaivm.com/media/raw/workspace/n.md"}}}}}]"""), "")
        assertEquals(2, turns[0].replies.size)
        val card = LinkPreview.read(turns[0].replies["browser-t1"]!!.removePrefix("[[r1_preview:").removeSuffix("]]"))!!
        assertEquals("Shoes", card.getString("title")); assertEquals("shop.com", card.getString("site")); assertEquals("remote:sandbox://workspace/s.jpg", card.getString("file"))
        assertEquals("\uD83D\uDCC4 Notes", turns[0].replies["f"])
    }
    @Test fun aFinishedSpaceIsACardThatOpensIt() {
        val data = """"kind":"space_build_completed","display_text":"Plants is ready","data":{"construction_status":"succeeded","display_name":"Plants","space_slug":"plants","preview_image":{"icon_url":"https://x.metaaivm.com/fs/raw/workspace/p/icon.webp?v=1","preview_card_url":"https://x.metaaivm.com/fs/raw/workspace/p/card.png"}}"""
        val turns = SideChats.turns(JSONArray("""[{"seq":1,"payload":{"event_name":"delta.presentation","message_id":"r",$data}},
          {"seq":2,"payload":{"event_name":"message.assistant","message_id":"m","display_text":"Done","widgets":[{$data}]}}]"""), "")
        val row = LinkPreview.read(turns[0].replies["r"]!!.removePrefix("[[r1_preview:").removeSuffix("]]"))!!
        assertEquals("r1space:plants", row.getString("url")); assertEquals("Plants", row.getString("title")); assertEquals("remote:workspace/p/card.png|workspace/p/icon.webp", row.getString("file"))
        assertEquals("Done\n" + turns[0].replies["r"], turns[0].replies["m"])
    }
}
