package com.example.ui.register

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.GujaratiFontFamily
import kotlinx.coroutines.launch

private sealed interface RegisterRoute {
    data object Hub : RegisterRoute
    data object Hadban : RegisterRoute
    data object Rescue : RegisterRoute
    data object Maraan : RegisterRoute
    data object WildlifeObs : RegisterRoute
    data object CustomBuilder : RegisterRoute
    data class CustomRun(val defId: String) : RegisterRoute
    data class MapView(val filter: RegisterMapFilter = RegisterMapFilter.ALL, val focusPinId: String? = null) : RegisterRoute
}

private data class RegisterHubCardData(
    val title: String,
    val subtitle: String,
    val count: Int,
    val color: Color,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun RegisterHubScreen(
    session: OfficerSession,
    currentUserId: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf(RegisterStore.loadSnapshot(context)) }
    var route by remember { mutableStateOf<RegisterRoute>(RegisterRoute.Hub) }

    BackHandler {
        if (route == RegisterRoute.Hub) onBack()
        else route = RegisterRoute.Hub
    }

    when (val active = route) {
        RegisterRoute.Hadban -> {
            HadbanRegisterScreen(
                entries = snapshot.hadban,
                customOptions = snapshot.customOptions,
                defaultBeat = session.assignedBeat,
                actorName = session.displayName,
                onSave = { entry ->
                    snapshot = RegisterStore.saveHadban(context, entry)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "HADBAN", entry.id, entry.toJson().toString())
                    }
                },
                onDelete = { id ->
                    snapshot = RegisterStore.deleteHadban(context, id)
                    scope.launch {
                        RegisterStore.deleteCloudRecord(context, "HADBAN", id)
                    }
                },
                onAddOption = { key, value ->
                    snapshot = RegisterStore.addDropdownOption(context, key, value)
                },
                onOpenMapView = { focusPinId ->
                    route = RegisterRoute.MapView(RegisterMapFilter.HADBAN, focusPinId)
                },
                onBack = { route = RegisterRoute.Hub }
            )
            return
        }

        RegisterRoute.Rescue -> {
            RescueRegisterScreen(
                entries = snapshot.rescue,
                customOptions = snapshot.customOptions,
                defaultBeat = session.assignedBeat,
                actorName = session.displayName,
                onSave = { entry ->
                    snapshot = RegisterStore.saveRescue(context, entry)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "RESCUE", entry.id, entry.toJson().toString())
                    }
                },
                onDelete = { id ->
                    snapshot = RegisterStore.deleteRescue(context, id)
                    scope.launch {
                        RegisterStore.deleteCloudRecord(context, "RESCUE", id)
                    }
                },
                onAddOption = { key, value ->
                    snapshot = RegisterStore.addDropdownOption(context, key, value)
                },
                onOpenMapView = { focusPinId ->
                    route = RegisterRoute.MapView(RegisterMapFilter.RESCUE, focusPinId)
                },
                onBack = { route = RegisterRoute.Hub }
            )
            return
        }

        RegisterRoute.Maraan -> {
            MaraanRegisterScreen(
                entries = snapshot.maraan,
                customOptions = snapshot.customOptions,
                defaultBeat = session.assignedBeat,
                actorName = session.displayName,
                onSave = { entry ->
                    snapshot = RegisterStore.saveMaraan(context, entry)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "MARAAN", entry.id, entry.toJson().toString())
                    }
                },
                onDelete = { id ->
                    snapshot = RegisterStore.deleteMaraan(context, id)
                    scope.launch {
                        RegisterStore.deleteCloudRecord(context, "MARAAN", id)
                    }
                },
                onAddOption = { key, value ->
                    snapshot = RegisterStore.addDropdownOption(context, key, value)
                },
                onOpenMapView = { focusPinId ->
                    route = RegisterRoute.MapView(RegisterMapFilter.MARAAN, focusPinId)
                },
                onBack = { route = RegisterRoute.Hub }
            )
            return
        }

        RegisterRoute.WildlifeObs -> {
            WildlifeObsRegisterScreen(
                session = session,
                entries = snapshot.wildlifeObs,
                profiles = snapshot.wildlifeProfiles,
                customOptions = snapshot.customOptions,
                onSaveEntry = { entry ->
                    snapshot = RegisterStore.saveWildlifeObs(context, entry)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "WILDLIFE_OBS", entry.id, entry.toJson().toString())
                    }
                },
                onDeleteEntry = { id ->
                    snapshot = RegisterStore.deleteWildlifeObs(context, id)
                    scope.launch {
                        RegisterStore.deleteCloudRecord(context, "WILDLIFE_OBS", id)
                    }
                },
                onSaveProfile = { profile ->
                    snapshot = RegisterStore.saveWildlifeProfile(context, profile)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "WILDLIFE_PROFILE", profile.id, profile.toJson().toString())
                    }
                },
                onAddOption = { key, value ->
                    snapshot = RegisterStore.addDropdownOption(context, key, value)
                },
                onOpenMapView = { focusPinId ->
                    route = RegisterRoute.MapView(RegisterMapFilter.OBS, focusPinId)
                },
                onBack = { route = RegisterRoute.Hub },
                onShowMessage = onShowMessage
            )
            return
        }

        RegisterRoute.CustomBuilder -> {
            CustomRegisterBuilderScreen(
                session = session,
                onCancel = { route = RegisterRoute.Hub },
                onCreate = { def ->
                    snapshot = RegisterStore.saveCustomDef(context, def)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "CUSTOM_DEF", def.id, def.toJson().toString())
                    }
                    onShowMessage("'${def.name}' રજિસ્ટર તૈયાર થઈ ગયું.")
                    route = RegisterRoute.Hub
                }
            )
            return
        }

        is RegisterRoute.CustomRun -> {
            val def = snapshot.customDefs.firstOrNull { it.id == active.defId }
            if (def == null) {
                route = RegisterRoute.Hub
                return
            }
            val defEntries = snapshot.customEntries.filter { it.registerId == def.id }
            CustomRegisterRunnerScreen(
                def = def,
                session = session,
                entries = defEntries,
                onSaveEntry = { entry ->
                    snapshot = RegisterStore.saveCustomEntry(context, entry)
                    scope.launch {
                        RegisterStore.pushCloudRecord(context, currentUserId, "CUSTOM_ENTRY", entry.id, entry.toJson().toString())
                    }
                },
                onDeleteEntry = { id ->
                    snapshot = RegisterStore.deleteCustomEntry(context, id)
                    scope.launch {
                        RegisterStore.deleteCloudRecord(context, "CUSTOM_ENTRY", id)
                    }
                },
                onDeleteRegister = {
                    snapshot = RegisterStore.deleteCustomDef(context, def.id)
                    scope.launch {
                        RegisterStore.deleteCloudRecord(context, "CUSTOM_DEF", def.id)
                    }
                    onShowMessage("'${def.name}' ડિલીટ થયું.")
                    route = RegisterRoute.Hub
                },
                onBack = { route = RegisterRoute.Hub },
                onShowMessage = onShowMessage
            )
            return
        }

        is RegisterRoute.MapView -> {
            RegisterMapViewScreen(
                snapshot = snapshot,
                initialFilter = active.filter,
                focusPinId = active.focusPinId,
                onBack = { route = RegisterRoute.Hub }
            )
            return
        }

        RegisterRoute.Hub -> Unit
    }

    val cards = remember(snapshot) {
        buildList {
            add(
                RegisterHubCardData(
                    title = "હદબાણ રજિસ્ટર",
                    subtitle = "પિલર સ્થિતિ & નકશો",
                    count = snapshot.hadban.size,
                    color = RegHadbanColor,
                    icon = Icons.Filled.LocationOn,
                    testTag = "register_card_hadban",
                    onClick = { route = RegisterRoute.Hadban }
                )
            )
            add(
                RegisterHubCardData(
                    title = "વન્યપ્રાણી રેસ્ક્યુ રજિસ્ટર",
                    subtitle = "પકડવું & છોડવું નોંધ",
                    count = snapshot.rescue.size,
                    color = RegRescueColor,
                    icon = Icons.Filled.MedicalServices,
                    testTag = "register_card_rescue",
                    onClick = { route = RegisterRoute.Rescue }
                )
            )
            add(
                RegisterHubCardData(
                    title = "મારણ રજિસ્ટર",
                    subtitle = "પશુ મારણ & વળતર નોંધ",
                    count = snapshot.maraan.size,
                    color = RegMaraanColor,
                    icon = Icons.Filled.Assignment,
                    testTag = "register_card_maraan",
                    onClick = { route = RegisterRoute.Maraan }
                )
            )
            add(
                RegisterHubCardData(
                    title = "વન્યપ્રાણી અવલોકન રજિસ્ટર",
                    subtitle = "6×3 વય/જાતિ & પ્રોફાઈલ",
                    count = snapshot.wildlifeObs.size,
                    color = RegObsColor,
                    icon = Icons.Filled.Visibility,
                    testTag = "register_card_wildlife_obs",
                    onClick = { route = RegisterRoute.WildlifeObs }
                )
            )
            snapshot.customDefs.forEach { def ->
                add(
                    RegisterHubCardData(
                        title = def.name,
                        subtitle = "કસ્ટમ રજિસ્ટર • ${def.fields.size} ફીલ્ડ",
                        count = snapshot.customEntries.count { it.registerId == def.id },
                        color = Color(def.colorHex),
                        icon = registerIconForKey(def.iconKey),
                        testTag = "register_card_custom_${def.id}",
                        onClick = { route = RegisterRoute.CustomRun(def.id) }
                    )
                )
            }
        }
    }

    val totalRecords = snapshot.hadban.size + snapshot.rescue.size + snapshot.maraan.size +
        snapshot.wildlifeObs.size + snapshot.customEntries.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RegBgLight)
    ) {
        RegisterTopHeader(
            title = "રજિસ્ટર",
            subtitle = "ગુજરાત વન વિભાગ • સત્તાવાર ફિલ્ડ રજિસ્ટર",
            accentColor = RegDeepGreen,
            onBack = onBack,
            rightAction = {
                Button(
                    onClick = { route = RegisterRoute.CustomBuilder },
                    colors = ButtonDefaults.buttonColors(containerColor = RegRoyalGold),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .heightIn(min = 42.dp)
                        .testTag("register_new_custom_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = RegDeepGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "નવું રજિસ્ટર બનાવો",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = RegDeepGreen,
                        maxLines = 1
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RegCreamWhite),
                    border = BorderStroke(1.dp, RegRoyalGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "સત્તાવાર રજિસ્ટર સંગ્રહ",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = RegDeepGreen
                            )
                            Text(
                                text = "ઓફલાઈન-ફર્સ્ટ • PDF / Excel એક્સપોર્ટ & ક્લાઉડ સિંક",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                        }
                        Surface(
                            color = RegDeepGreen,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = totalRecords.toString(),
                                    style = RegTabularStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                                    color = RegRoyalGoldSoft
                                )
                                Text(
                                    text = "કુલ નોંધ",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 10.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    val totalGpsPins = remember(snapshot) { buildRegisterMapPins(snapshot).size }
                    HorizontalDivider(color = RegRoyalGold.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { route = RegisterRoute.MapView(RegisterMapFilter.ALL, null) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("register_hub_map_view_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Map, contentDescription = null, tint = RegDeepGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = "બધા રજિસ્ટરનો મેપ વ્યુ ($totalGpsPins GPS પિન)",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = RegDeepGreen
                            )
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = "મેપ વ્યુ ખોલો", tint = RegDeepGreen)
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    cards.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { card ->
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.2.dp, card.color.copy(alpha = 0.28f)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 148.dp)
                                        .clickable(onClick = card.onClick)
                                        .testTag(card.testTag)
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .background(card.color)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(card.color.copy(alpha = 0.12f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = card.icon,
                                                        contentDescription = card.title,
                                                        tint = card.color,
                                                        modifier = Modifier.size(23.dp)
                                                    )
                                                }
                                                Surface(
                                                    color = card.color,
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Text(
                                                        text = card.count.toString(),
                                                        style = RegTabularStyle.copy(
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.ExtraBold
                                                        ),
                                                        color = RegRoyalGoldSoft,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = card.title,
                                                fontFamily = GujaratiFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = RegDeepGreen,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = card.subtitle,
                                                fontFamily = GujaratiFontFamily,
                                                fontSize = 11.sp,
                                                color = Color(0xFF475569),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
