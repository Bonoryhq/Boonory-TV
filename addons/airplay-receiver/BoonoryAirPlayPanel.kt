// SPDX-License-Identifier: GPL-3.0-only
package io.github.jqssun.airplay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.service.AirPlayService.ServerState
import io.github.jqssun.airplay.viewmodel.LocalNetworkAccess
import io.github.jqssun.airplay.viewmodel.MainViewModel

@Composable
internal fun BoonoryAirPlayPanel(vm: MainViewModel, requestNetwork: () -> Unit, close: () -> Unit) {
    val state by vm.serverState.collectAsState()
    val network by vm.localNetwork.collectAsState()
    val count by vm.connectionCount.collectAsState()
    val pin by vm.pinCode.collectAsState()
    val name by vm.pref(Prefs.SERVER_NAME).collectAsState()
    val focus = remember { FocusRequester() }
    val shape = RoundedCornerShape(20.dp)
    val needsNetwork = network != LocalNetworkAccess.GRANTED
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .30f)).focusProperties { canFocus = false }.clickable(onClick = close))
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 84.dp, end = 56.dp)
                .widthIn(max = 300.dp).width(300.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF2A2A2E), Color(0xFF161618))), shape)
                .border(1.dp, Color(0x33FFFFFF), shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("AirPlay", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Medium)
            Text(name, color = Color(0xFFF2F2F2), fontSize = 16.sp)
            val label = when {
                needsNetwork -> stringResource(R.string.local_network_label)
                state == ServerState.ERROR -> stringResource(R.string.error_starting_server)
                state == ServerState.STOPPED -> stringResource(R.string.server_stopped)
                count > 0 -> stringResource(R.string.connected_count, count)
                else -> stringResource(R.string.waiting_for_connection)
            }
            Text(label, color = if (state == ServerState.RUNNING) Color(0xFF9ED7B0) else Color(0xBFFFFFFF), fontSize = 14.sp)
            if (state == ServerState.RUNNING && count == 0 && pin == null) {
                Text(stringResource(R.string.boonory_airplay_hint), color = Color(0xBFFFFFFF), fontSize = 14.sp)
            }
            if (pin != null) {
                Text(stringResource(R.string.dialog_pin_title), color = Color(0xBFFFFFFF), fontSize = 14.sp)
                Text(pin.orEmpty(), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            }
            if (needsNetwork) {
                Button(onClick = requestNetwork, modifier = Modifier.fillMaxWidth().dpadFocus()) {
                    Text(stringResource(R.string.btn_allow))
                }
            } else if (state != ServerState.RUNNING) {
                Button(onClick = vm::startServer, modifier = Modifier.fillMaxWidth().dpadFocus()) {
                    Text(stringResource(R.string.btn_start))
                }
            }
            Button(
                onClick = close,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).dpadFocus(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF), contentColor = Color.White)
            ) { Text(stringResource(if (state == ServerState.RUNNING) R.string.btn_stop else R.string.boonory_airplay_close)) }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocusUntilLanded() }
}
