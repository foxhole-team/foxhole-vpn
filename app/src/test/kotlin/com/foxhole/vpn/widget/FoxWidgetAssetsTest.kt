package com.foxhole.vpn.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Node
import java.io.File
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory

class FoxWidgetAssetsTest {
    @Test
    fun `round power action follows the text and matches the logo in every status layout`() {
        listOf(
            "widget_status",
            "widget_status_compact",
            "widget_status_ar",
            "widget_status_compact_ar"
        ).forEach { layout ->
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
                resourceRoot().resolve("layout/$layout.xml")
            )
            val frames = document.getElementsByTagName("FrameLayout")
            val touch = (0 until frames.length).map(
                frames::item
            ).single { attribute(it, "id") == "@+id/widget_status_logo_touch" }
            val action = (0 until frames.length).map(frames::item).single {
                attribute(it, "id") == "@+id/widget_status_power_touch"
            }
            val row = action.parentNode
            val children = (0 until row.childNodes.length).map(
                row.childNodes::item
            ).filter { it.nodeType == Node.ELEMENT_NODE }
            assertEquals("@+id/widget_status_header", attribute(row, "id"))
            assertEquals("@+id/widget_status_logo_touch", attribute(children[0], "id"))
            assertEquals(3, children.size)
            assertEquals("LinearLayout", children[1].nodeName)
            assertEquals(action, children[2])
            assertEquals("wrap_content", attribute(children[1], "layout_width"))
            assertEquals("8dp", attribute(children[1], "layout_marginStart"))
            assertEquals("8dp", attribute(children[1], "layout_marginEnd"))
            val logo = (0 until touch.childNodes.length).map(
                touch.childNodes::item
            ).first { it.nodeType == Node.ELEMENT_NODE }
            assertEquals("38dp", attribute(logo, "layout_width"))
            assertEquals("38dp", attribute(logo, "layout_height"))
            assertEquals("48dp", attribute(action, "layout_width"))
            assertEquals("48dp", attribute(action, "layout_height"))
            assertEquals("@string/widget_connect", attribute(action, "contentDescription"))
        }
    }

    @Test
    fun `connected animation uses the six original size png frames at 320ms`() {
        val root = resourceRoot()
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(root.resolve("layout/widget_fox_connected.xml"))
        val flipper = document.getElementsByTagName("ViewFlipper").item(0)
        assertEquals("true", flipper.attributes.getNamedItem("android:autoStart").nodeValue)
        assertEquals("320", flipper.attributes.getNamedItem("android:flipInterval").nodeValue)
        val images = document.getElementsByTagName("ImageView")
        assertEquals(6, images.length)
        (1..6).forEach { frame ->
            assertEquals(
                "@drawable/fhg_status_frame_$frame",
                images.item(frame - 1).attributes.getNamedItem("android:src").nodeValue,
            )
            val image = ImageIO.read(root.resolve("drawable-nodpi/fhg_status_frame_$frame.png"))
            assertEquals(627, image.width)
            assertEquals(627, image.height)
            assertTrue(image.colorModel.hasAlpha())
        }
    }

    private fun attribute(node: Node, name: String): String? =
        node.attributes.getNamedItem("android:$name")?.nodeValue

    private fun resourceRoot(): File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.resolve("layout/widget_fox_connected.xml").isFile }
}
