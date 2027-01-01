package rykode.puff.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rykode.puff.PuffAnimatedNumber
import rykode.puff.PuffCascadeItem
import rykode.puff.PuffCascadeRole
import rykode.puff.PuffDialog
import rykode.puff.PuffDisclosure
import rykode.puff.PuffIconAnimation
import rykode.puff.PuffMotion
import rykode.puff.PuffMotionIntensity
import rykode.puff.PuffMotionPrefs
import rykode.puff.PuffPopover
import rykode.puff.PuffPresence
import rykode.puff.PuffPresenceSpecs
import rykode.puff.PuffRevealKind
import rykode.puff.PuffRevealScope
import rykode.puff.PuffViewEntrance
import rykode.puff.puffClickable
import rykode.puff.puffDragLift
import rykode.puff.puffIcon
import rykode.puff.puffReveal

private val page = Color(0xFF14151A)
private val card = Color(0xFF20222A)
private val raised = Color(0xFF2E313C)
private val ink = Color(0xFFECEDF2)
private val round = RoundedCornerShape(14.dp)

class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { Demo() }
    }
}

@Composable
private fun Label(text: String, size: TextUnit = 15.sp, weight: FontWeight = FontWeight.Normal) = BasicText(text, style = TextStyle(ink, size, weight))

@Composable
private fun Press(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.puffClickable(round, ink, onClick = onClick).clip(round).background(raised).padding(16.dp, 12.dp)) { Label(text) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Box(Modifier.puffReveal(PuffRevealKind.Heading)) { Label(title, 20.sp, FontWeight.SemiBold) }
    Box(Modifier.puffReveal().fillMaxWidth().clip(round).background(card).padding(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun Demo() {
    var prefs by remember { mutableStateOf(PuffMotionPrefs()) }
    var opened by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    PuffMotion(prefs) {
        Box(Modifier.fillMaxSize().background(page).systemBarsPadding()) {
            key(opened) {
                PuffRevealScope {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
                        Section("Settings") {
                            Press("Open the page again") { opened++ }
                            Press("Speed ${prefs.speed}") { prefs = prefs.copy(speed = if (prefs.speed == 1.5f) 0.3f else 1.5f) }
                            Press(prefs.intensity.name) { prefs = prefs.copy(intensity = PuffMotionIntensity.entries.after(prefs.intensity)) }
                            Press("Entrance: ${prefs.entrance.name}") { prefs = prefs.copy(entrance = PuffViewEntrance.entries.after(prefs.entrance)) }
                        }
                        Section("Comes and goes") {
                            Menu()
                            Press("Dialog") { dialog = true }
                            Press("Toast") { toast = !toast }
                            Press("Side panel") { panel = true }
                            Tip()
                        }
                        Section("Fold") { Fold() }
                        Section("Number") { Number() }
                        Section("Icons, on a press") { PuffIconAnimation.entries.forEach { Icon(it) } }
                        Section("Lift") { Lift() }
                        Section("Further down") { Label("Each of these waited until you scrolled to it.") }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
                PuffPresence(toast, PuffPresenceSpecs.toast) { Box(Modifier.clip(round).background(raised).padding(16.dp)) { Label("Saved") } }
            }
        }
        PuffPresence(panel, PuffPresenceSpecs.backdrop) { Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(null, null) { panel = false }) }
        Box(Modifier.fillMaxSize(), Alignment.CenterEnd) {
            PuffPresence(panel, PuffPresenceSpecs.panel) { Box(Modifier.fillMaxHeight().width(260.dp).background(card).systemBarsPadding().padding(20.dp)) { Press("Close") { panel = false } } }
        }
        PuffDialog(dialog, { dialog = false }) {
            Column(Modifier.widthIn(max = 340.dp).clip(round).background(card).padding(20.dp), Arrangement.spacedBy(14.dp)) {
                PuffCascadeItem { Label("A dialog", 20.sp, FontWeight.SemiBold) }
                PuffCascadeItem { Label("The dimming, the box and its parts run on one clock.") }
                PuffCascadeItem { Press("Close") { dialog = false } }
            }
        }
    }
}

private fun <T> List<T>.after(now: T) = this[(indexOf(now) + 1) % size]

@Composable
private fun Menu() {
    var open by remember { mutableStateOf(false) }
    Box {
        Press("Menu") { open = !open }
        PuffPopover(open, { open = false }) {
            Column(Modifier.clip(round).background(raised).padding(6.dp)) {
                for (line in listOf("Rename", "Move", "Share", "Delete")) PuffCascadeItem(role = PuffCascadeRole.MenuItem) {
                    Box(Modifier.puffClickable(round, ink) { open = false }.padding(14.dp, 10.dp)) { Label(line) }
                }
            }
        }
    }
}

@Composable
private fun Tip() {
    var shown by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Press("Tooltip") { shown = !shown }
        PuffPresence(shown, PuffPresenceSpecs.tooltip, Modifier.padding(start = 8.dp), TransformOrigin(0f, 0.5f)) {
            Box(Modifier.clip(round).background(ink).padding(10.dp, 6.dp)) { BasicText("A tip", style = TextStyle(page, 13.sp)) }
        }
    }
}

@Composable
private fun Fold() {
    var open by remember { mutableStateOf(false) }
    Column {
        Press(if (open) "Shut" else "Open") { open = !open }
        PuffDisclosure(open) {
            Column(Modifier.padding(top = 10.dp)) { repeat(5) { PuffCascadeItem(role = PuffCascadeRole.Disclosure) { Box(Modifier.padding(4.dp)) { Label("Line ${it + 1}") } } } }
        }
    }
}

@Composable
private fun Number() {
    var value by remember { mutableLongStateOf(1284) }
    PuffAnimatedNumber(value, style = TextStyle(ink, 34.sp, FontWeight.SemiBold))
    Press("Less") { value -= 387 }
    Press("More") { value += 1219 }
}

@Composable
private fun Icon(animation: PuffIconAnimation) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.puffClickable(round, ink, interactionSource = source) {}.clip(round).background(raised).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.puffIcon(animation, source)) { Label("➜", 22.sp) }
        Label(animation.name, 12.sp)
    }
}

@Composable
private fun Lift() {
    var up by remember { mutableStateOf(false) }
    Press(if (up) "Put down" else "Pick up", Modifier.puffDragLift(up, scale = 1.1f)) { up = !up }
}
