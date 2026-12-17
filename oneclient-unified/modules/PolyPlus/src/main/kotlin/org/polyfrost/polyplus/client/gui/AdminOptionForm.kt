@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField
import org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions

/** Shared, bounded controls for the private module settings. Changes stay in the card's draft. */
internal class AdminOptionForm(private val root: Any, private val changed: () -> Unit) {
    private fun field(path: String): Pair<Any, java.lang.reflect.Field> {
        val parts = path.split('.'); var owner = root
        for (name in parts.dropLast(1)) owner = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
        return owner to owner.javaClass.getDeclaredField(parts.last()).apply { isAccessible = true }
    }
    private fun read(path: String): Any { val (owner, f) = field(path); return f.get(owner) }
    private fun write(path: String, value: Any) {
        if (!AdminFeatures.enabled()) return
        val (owner, f) = field(path)
        val converted=if(value is Collection<*> && java.util.List::class.java.isAssignableFrom(f.type))value.toList() else value
        f.set(owner, converted); changed()
    }
    @Composable fun title(text: String) = SocialText(text, color = OneConfigTheme.current.textColor, fontSize = 14.sp)
    @Composable fun toggle(label: String, path: String) {
        val value = read(path) as Boolean
        Chip(label, selected = value) { write(path, !value) }
    }
    @Composable fun number(label: String, path: String, min: Double, max: Double) {
        val value = read(path) as Number
        val integer = value is Int || value is Long
        var text by remember(root, path) { mutableStateOf(value.toString()) }
        fun valid(s: String) = s.toDoubleOrNull()?.takeIf { it.isFinite() && it in min..max && (!integer || it % 1.0 == 0.0) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText(label, color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
            WardrobeTextField(text, { draft ->
                if (AdminFeatures.enabled()) {
                    text = draft
                    valid(draft)?.let { n -> write(path, when (value) { is Int -> n.toInt(); is Long -> n.toLong(); is Float -> n.toFloat(); else -> n }) }
                }
            }, "$min–$max", Modifier.width(160.dp), maxLength = 16)
        }
        if (valid(text) == null) SocialText("Enter ${if (integer) "an integer" else "a value"} from $min to $max",
            color = OneConfigTheme.current.textColorSecondary, fontSize = 11.sp)
    }
    @Composable fun choice(label: String, path: String, choices: List<String>) {
        val value = read(path) as String
        SocialText(label, color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
        choices.chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { entry -> Chip(entry, selected = value == entry) { write(path, entry) } }
        } }
    }
    @Composable fun text(label: String,path: String,max: Int=4096) {
        SocialText(label,color=OneConfigTheme.current.textColorSecondary,fontSize=12.sp)
        WardrobeTextField(read(path) as String,{write(path,it)},label,Modifier.fillMaxWidth(),maxLength=max)
    }
    @Suppress("UNCHECKED_CAST") @Composable fun lines(path: String) {
        val lines=read(path) as List<String>
        for((index,line)in lines.withIndex()) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            WardrobeTextField(line,{new->write(path,lines.toMutableList().apply {set(index,new)})},"Text",Modifier.weight(1f),maxLength=4096)
            Chip("Remove",selected=false) {write(path,lines.filterIndexed {i,_->i!=index})}
        }
        Chip("Add line",selected=false) {if(lines.size<256)write(path,lines+"")}
    }
    @Suppress("UNCHECKED_CAST") @Composable fun curve(path: String) {
        val points=read(path) as List<TargetRenderingOptions.CurvePoint>
        for((index,point)in points.withIndex()) {
            title("Point ${index+1}")
            val child=AdminOptionForm(point,changed)
            child.number("Progress","x",0.0,1.0);child.number("Degrees","y",-180.0,180.0)
            if(points.size>2)Chip("Remove point",selected=false) {write(path,points.filterIndexed {i,_->i!=index})}
        }
        Chip("Add point",selected=false) {if(points.size<256)write(path,points+TargetRenderingOptions.CurvePoint(.5f,0f))}
    }
    @Suppress("UNCHECKED_CAST")
    @Composable fun multi(label: String, path: String, choices: List<String>, ordered: Boolean = false) {
        val value = read(path) as Collection<String>
        SocialText(label, color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
        choices.chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { entry -> Chip(entry, selected = entry in value) {
                val updated = if (entry in value) value - entry else value + entry
                if (!ordered || updated.isNotEmpty()) write(path, if (ordered) updated.toList() else updated.toSet())
            } }
        } }
        if (ordered) value.forEachIndexed { index, entry -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SocialText("${index + 1}. $entry", color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
            if (index > 0) Chip("Move up", selected = false) {
                val updated = value.toMutableList(); java.util.Collections.swap(updated, index, index - 1); write(path, updated)
            }
        } }
    }
}
