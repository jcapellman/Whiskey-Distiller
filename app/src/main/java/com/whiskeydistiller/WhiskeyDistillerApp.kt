package com.whiskeydistiller

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private enum class Screen(val title: String) {
    HOME("Whiskey Distiller"),
    NEW_GAME("New Game"),
    LOAD_GAME("Load Game"),
    DASHBOARD("Distillery"),
    WAREHOUSES("Warehouses"),
    BATCHES("Batch Management"),
    EVENTS("Events"),
    FINANCIALS("Financials"),
    SAVE("Save Game"),
    OPTIONS("Options"),
    ABOUT("About"),
}

private fun Screen.artwork(): Artwork = when (this) {
    Screen.HOME, Screen.DASHBOARD, Screen.ABOUT -> Artwork.DISTILLERY
    Screen.NEW_GAME -> Artwork.STILL
    Screen.LOAD_GAME, Screen.SAVE -> Artwork.SAVE
    Screen.WAREHOUSES -> Artwork.WAREHOUSE
    Screen.BATCHES -> Artwork.BATCH
    Screen.EVENTS -> Artwork.EVENTS
    Screen.FINANCIALS -> Artwork.FINANCIALS
    Screen.OPTIONS -> Artwork.SETTINGS
}

@Composable
fun WhiskeyDistillerApp(database: GameDatabase) {
    val screens = remember { mutableStateListOf(Screen.HOME) }
    var gameId by remember { mutableStateOf<Long?>(null) }
    var revision by remember { mutableStateOf(0) }
    var confirmTurn by remember { mutableStateOf(false) }
    val current = screens.last()
    val game = remember(gameId, revision) { gameId?.let(database::game) }

    fun navigate(screen: Screen) {
        screens.add(screen)
    }

    fun back() {
        if (screens.size > 1) screens.removeAt(screens.lastIndex)
    }

    BackHandler(enabled = screens.size > 1, onBack = ::back)

    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.surface,
                    ),
                ),
            ),
    ) {
        ScreenBackground(current.artwork())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (current != Screen.HOME) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = ::back) { Text("‹  BACK") }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        current.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (current != Screen.DASHBOARD) {
                    ScreenBanner(current.title, current.artwork())
                }
            }

            when (current) {
                Screen.HOME -> HomeScreen(
                    onNewGame = { navigate(Screen.NEW_GAME) },
                    onLoadGame = { navigate(Screen.LOAD_GAME) },
                    onOptions = { navigate(Screen.OPTIONS) },
                    onAbout = { navigate(Screen.ABOUT) },
                )
                Screen.NEW_GAME -> NewGameScreen(
                    onStart = { player, distillery ->
                        gameId = database.createGame(distillery, player)
                        revision++
                        navigate(Screen.DASHBOARD)
                    },
                )
                Screen.LOAD_GAME -> LoadGameScreen(database.games()) { selected ->
                    gameId = selected.id
                    revision++
                    navigate(Screen.DASHBOARD)
                }
                Screen.DASHBOARD -> {
                    if (game == null) {
                        Text("This saved game is no longer available.")
                        OutlinedButton(onClick = ::back) { Text("Return") }
                    } else {
                        DashboardScreen(
                            game = game,
                            onWarehouses = { navigate(Screen.WAREHOUSES) },
                            onBatches = { navigate(Screen.BATCHES) },
                            onEvents = { navigate(Screen.EVENTS) },
                            onFinancials = { navigate(Screen.FINANCIALS) },
                            onSave = { navigate(Screen.SAVE) },
                            onOptions = { navigate(Screen.OPTIONS) },
                            onNextTurn = {
                                confirmTurn = true
                            },
                        )
                        if (confirmTurn) {
                            val cost = database.batches(game.id).sumOf { it.barrels.toDouble() } * GameDatabase.BARREL_COST
                            AlertDialog(
                                onDismissRequest = { confirmTurn = false },
                                title = { Text("Advance one quarter?") },
                                text = { Text("Your batches will age 3 months. Storage will cost ${money(cost)}; cash afterward: ${money(game.cash - cost)}. Release a batch first if you need cash.") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        database.nextTurn(game.id)
                                        revision++
                                        confirmTurn = false
                                    }) { Text("Advance") }
                                },
                                dismissButton = { TextButton(onClick = { confirmTurn = false }) { Text("Cancel") } },
                            )
                        }
                    }
                }
                Screen.WAREHOUSES -> game?.let {
                    WarehouseScreen(
                        warehouses = database.warehouses(it.id),
                        onAdd = { name, capacity ->
                            database.addWarehouse(it.id, name, capacity)
                            revision++
                        },
                    )
                }
                Screen.BATCHES -> game?.let {
                    BatchScreen(
                        warehouses = database.warehouses(it.id),
                        batches = database.batches(it.id),
                        cash = it.cash,
                        onAdd = { warehouse, name, barrels, type ->
                            database.addBatch(it.id, warehouse.id, name, barrels, type)
                            revision++
                        },
                        onRelease = { batch ->
                            database.releaseBatch(it.id, batch.id)
                            revision++
                        },
                        onFunding = {
                            database.emergencyFunding(it.id)
                            revision++
                        },
                    )
                }
                Screen.EVENTS -> game?.let { EventScreen(database.events(it.id)) }
                Screen.FINANCIALS -> game?.let { FinancialScreen(database.ledger(it.id)) }
                Screen.SAVE -> SaveScreen(game)
                Screen.OPTIONS -> OptionsScreen()
                Screen.ABOUT -> AboutScreen()
            }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    onNewGame: () -> Unit,
    onLoadGame: () -> Unit,
    onOptions: () -> Unit,
    onAbout: () -> Unit,
) {
    Spacer(Modifier.height(8.dp))
    Box(contentAlignment = Alignment.BottomStart) {
        DistilleryArtwork(height = 300.dp)
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "CRAFT • PATIENCE • LEGACY",
                color = Color(0xFFFFD18A),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "A spirit of\nyour own.",
                color = Color.White,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
            )
            Text(
                "Build a distillery. Age your spirit. Make your mark.",
                color = Color.White.copy(alpha = 0.88f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    ActionButton("New Game", onNewGame)
    OutlinedButton(onClick = onLoadGame, modifier = Modifier.fillMaxWidth()) { Text("Continue a Game") }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onOptions, modifier = Modifier.weight(1f)) { Text("Options") }
        OutlinedButton(onClick = onAbout, modifier = Modifier.weight(1f)) { Text("About") }
    }
}

@Composable
private fun NewGameScreen(onStart: (String, String) -> Unit) {
    var player by remember { mutableStateOf("") }
    var distillery by remember { mutableStateOf("") }
    Text("Start with $100.00 and grow your whiskey business one quarter at a time.")
    OutlinedTextField(player, { player = it }, label = { Text("Your name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(distillery, { distillery = it }, label = { Text("Distillery name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    ActionButton("Start Game", { onStart(player.trim(), distillery.trim()) }, enabled = player.isNotBlank() && distillery.isNotBlank())
}

@Composable
private fun LoadGameScreen(games: List<Game>, onLoad: (Game) -> Unit) {
    if (games.isEmpty()) {
        InfoCard("No saved games yet. Start a new distillery to begin.")
        return
    }
    games.forEach { game ->
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(game.distilleryName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Owner: ${game.playerName}  |  Q${game.quarter} ${game.year}")
                Text("Cash: ${money(game.cash)}")
                Button(onClick = { onLoad(game) }) { Text("Load Game") }
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    game: Game,
    onWarehouses: () -> Unit,
    onBatches: () -> Unit,
    onEvents: () -> Unit,
    onFinancials: () -> Unit,
    onSave: () -> Unit,
    onOptions: () -> Unit,
    onNextTurn: () -> Unit,
) {
    Box(contentAlignment = Alignment.BottomStart) {
        DistilleryArtwork(height = 180.dp)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "DISTILLERY JOURNAL",
                color = Color(0xFFFFD18A),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                game.distilleryName,
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Q${game.quarter}  •  ${game.year}",
                color = Color.White.copy(alpha = 0.88f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("AVAILABLE CASH", money(game.cash), Modifier.weight(1f))
        StatCard("CURRENT SEASON", "Q${game.quarter} · ${game.year}", Modifier.weight(1f))
    }
    Text("YOUR DISTILLERY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationTile("Warehouses", "Store and age barrels", Artwork.WAREHOUSE, onWarehouses, Modifier.weight(1f))
        NavigationTile("Batches", "Manage your spirit", Artwork.BATCH, onBatches, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationTile("Events", "Quarterly updates", Artwork.EVENTS, onEvents, Modifier.weight(1f))
        NavigationTile("Financials", "Review your books", Artwork.FINANCIALS, onFinancials, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onOptions, modifier = Modifier.weight(1f)) { Text("Options") }
        OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Save") }
    }
    ActionButton("Advance to Next Quarter  →", onNextTurn)
}

@Composable
private fun WarehouseScreen(warehouses: List<Warehouse>, onAdd: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var capacity by remember { mutableStateOf(50) }
    var expanded by remember { mutableStateOf(false) }

    Text("Warehouses hold aging barrels. Their capacity is measured in barrels.")
    OutlinedTextField(name, { name = it }, label = { Text("Warehouse name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("Capacity: $capacity barrels") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(50, 100, 1_000, 5_000, 10_000).forEach { size ->
                DropdownMenuItem(
                    text = { Text("$size barrels") },
                    onClick = { capacity = size; expanded = false },
                )
            }
        }
    }
    Button(
        onClick = { onAdd(name.trim(), capacity); name = "" },
        enabled = name.isNotBlank(),
    ) { Text("Create Warehouse") }
    Text("Your Warehouses", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    if (warehouses.isEmpty()) InfoCard("No warehouses yet.")
    warehouses.forEach {
        InfoCard(
            it.name,
            "${"%,d".format(it.barrelsStored)} / ${"%,d".format(it.capacity)} barrels used",
        )
    }
}

@Composable
private fun BatchScreen(
    warehouses: List<Warehouse>,
    batches: List<Batch>,
    cash: Double,
    onAdd: (Warehouse, String, Int, String) -> Unit,
    onRelease: (Batch) -> Unit,
    onFunding: () -> Unit,
) {
    var dialog by remember { mutableStateOf(false) }
    var releasing by remember { mutableStateOf<Batch?>(null) }
    var confirmingFunding by remember { mutableStateOf(false) }
    Text("Produce for ${money(GameDatabase.PRODUCTION_COST)} per barrel and pay ${money(GameDatabase.BARREL_COST)} per barrel each quarter. Release anytime for ${money(GameDatabase.RELEASE_BASE)} per barrel, plus ${money(GameDatabase.RELEASE_PER_QUARTER)} for each quarter aged.")
    Text("Available cash: ${money(cash)}", fontWeight = FontWeight.Bold)
    if (warehouses.isEmpty()) {
        InfoCard("Create a warehouse before starting a batch.")
    } else if (warehouses.none { it.barrelsStored < it.capacity }) {
        InfoCard("All warehouses are full. Create another warehouse before starting a batch.")
    } else {
        Button(onClick = { dialog = true }, enabled = cash >= GameDatabase.PRODUCTION_COST) { Text("Start a Batch") }
        if (cash < GameDatabase.PRODUCTION_COST && batches.isNotEmpty()) Text("Release a batch to raise cash for production.")
    }
    if (cash < GameDatabase.PRODUCTION_COST && batches.isEmpty()) {
        InfoCard("Out of working capital?", "Emergency funding restores your cash to ${money(GameDatabase.STARTING_CASH)} so you can start again.")
        OutlinedButton(onClick = { confirmingFunding = true }) { Text("Request emergency funding") }
    }
    if (batches.isEmpty()) InfoCard("No batches in production.")
    batches.forEach {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ArtworkIcon(Artwork.BATCH, Modifier.width(40.dp).height(40.dp), MaterialTheme.colorScheme.primary)
                    Column {
                        Text(it.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${it.type} · ${it.barrels} barrels · ${it.ageMonths} months", style = MaterialTheme.typography.bodyMedium)
                        Text(it.warehouseName, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Release value: ${money(releaseValue(it.barrels, it.ageMonths))}", fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { releasing = it }) { Text("Release batch") }
            }
        }
    }
    if (dialog) {
        NewBatchDialog(warehouses, cash, onDismiss = { dialog = false }) { warehouse, name, barrels, type ->
            onAdd(warehouse, name, barrels, type)
            dialog = false
        }
    }
    releasing?.let { batch ->
        AlertDialog(
            onDismissRequest = { releasing = null },
            title = { Text("Release ${batch.name}?") },
            text = { Text("Sell all ${batch.barrels} barrels for ${money(releaseValue(batch.barrels, batch.ageMonths))}. This frees their warehouse space and stops future storage charges.") },
            confirmButton = { TextButton(onClick = { onRelease(batch); releasing = null }) { Text("Release") } },
            dismissButton = { TextButton(onClick = { releasing = null }) { Text("Cancel") } },
        )
    }
    if (confirmingFunding) {
        AlertDialog(
            onDismissRequest = { confirmingFunding = false },
            title = { Text("Request emergency funding?") },
            text = { Text("Your cash will be restored to ${money(GameDatabase.STARTING_CASH)}. The funding will appear in your financials.") },
            confirmButton = { TextButton(onClick = { onFunding(); confirmingFunding = false }) { Text("Request funding") } },
            dismissButton = { TextButton(onClick = { confirmingFunding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NewBatchDialog(
    warehouses: List<Warehouse>,
    cash: Double,
    onDismiss: () -> Unit,
    onCreate: (Warehouse, String, Int, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var barrelsText by remember { mutableStateOf("1") }
    var type by remember { mutableStateOf("BOURBON") }
    var warehouse by remember { mutableStateOf(warehouses.first { it.barrelsStored < it.capacity }) }
    var choosingWarehouse by remember { mutableStateOf(false) }
    var choosingType by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start a Batch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Batch name") }, singleLine = true)
                OutlinedTextField(
                    barrelsText,
                    { barrelsText = it.filter(Char::isDigit) },
                    label = { Text("Number of barrels") },
                    singleLine = true,
                )
                val barrels = barrelsText.toIntOrNull()
                if (barrels != null && barrels > 0) {
                    Text("Production: ${money(barrels * GameDatabase.PRODUCTION_COST)} · Quarterly storage: ${money(barrels * GameDatabase.BARREL_COST)}")
                    if (barrels * GameDatabase.PRODUCTION_COST > cash) Text("Not enough cash.", color = MaterialTheme.colorScheme.error)
                }
                Column {
                    Box {
                        OutlinedButton(onClick = { choosingType = true }) { Text("Type: $type") }
                        DropdownMenu(expanded = choosingType, onDismissRequest = { choosingType = false }) {
                            listOf("WHISKEY", "RYE", "SCOTCH", "BOURBON").forEach { value ->
                                DropdownMenuItem(text = { Text(value) }, onClick = { type = value; choosingType = false })
                            }
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { choosingWarehouse = true }) {
                            Text("Warehouse: ${warehouse.name}")
                        }
                        DropdownMenu(expanded = choosingWarehouse, onDismissRequest = { choosingWarehouse = false }) {
                            warehouses.filter { it.barrelsStored < it.capacity }.forEach { value ->
                                DropdownMenuItem(text = { Text(value.name) }, onClick = { warehouse = value; choosingWarehouse = false })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(warehouse, name.trim(), barrelsText.toInt(), type) },
                enabled = name.isNotBlank() &&
                    (barrelsText.toIntOrNull() ?: 0) > 0 &&
                    (barrelsText.toIntOrNull() ?: Int.MAX_VALUE) <= warehouse.capacity - warehouse.barrelsStored &&
                    (barrelsText.toIntOrNull() ?: Int.MAX_VALUE) * GameDatabase.PRODUCTION_COST <= cash,
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EventScreen(events: List<GameEvent>) {
    if (events.isEmpty()) InfoCard("No events yet. Advance a turn to see what happens at your distillery.")
    events.forEach { InfoCard(it.date, it.description) }
}

@Composable
private fun FinancialScreen(entries: List<LedgerEntry>) {
    if (entries.isEmpty()) InfoCard("No transactions yet. Batch storage costs will appear here.")
    entries.forEach {
        InfoCard(it.description, "${it.date}  |  ${money(it.amount)}")
    }
}

@Composable
private fun SaveScreen(game: Game?) {
    if (game == null) {
        InfoCard("No active game to save.")
    } else {
        InfoCard("Game saved automatically", "${game.distilleryName} is stored on this device after every change.")
    }
}

@Composable
private fun OptionsScreen() {
    InfoCard("Display", "The game follows your Android system light or dark theme.")
    InfoCard("Game saves", "Saved games are stored locally on this device.")
}

@Composable
private fun AboutScreen() {
    Text("Whiskey Distiller")
    Text("A distillery management game. Play as both master distiller and business owner.")
    Text("Build your warehouses, craft batches, and balance storage costs as the years pass.")
}

@Composable
private fun DistilleryArtwork(height: Dp) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
    ) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF263B38), Color(0xFF8F5B3C)),
                endY = h,
            ),
        )
        drawCircle(
            color = Color(0xFFE8B875),
            radius = h * 0.12f,
            center = Offset(w * 0.79f, h * 0.25f),
        )

        val distantHill = Path().apply {
            moveTo(0f, h * 0.68f)
            cubicTo(w * 0.17f, h * 0.48f, w * 0.28f, h * 0.70f, w * 0.48f, h * 0.58f)
            cubicTo(w * 0.70f, h * 0.42f, w * 0.83f, h * 0.70f, w, h * 0.53f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(distantHill, Color(0xFF435348))
        val foregroundHill = Path().apply {
            moveTo(0f, h * 0.81f)
            cubicTo(w * 0.25f, h * 0.60f, w * 0.44f, h * 0.83f, w * 0.67f, h * 0.70f)
            cubicTo(w * 0.82f, h * 0.60f, w * 0.93f, h * 0.73f, w, h * 0.65f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(foregroundHill, Color(0xFF263A32))

        val buildingLeft = w * 0.29f
        val buildingTop = h * 0.40f
        val buildingWidth = w * 0.43f
        val buildingHeight = h * 0.40f
        drawRect(
            color = Color(0xFF8A5638),
            topLeft = Offset(buildingLeft, buildingTop),
            size = Size(buildingWidth, buildingHeight),
        )
        val roof = Path().apply {
            moveTo(buildingLeft - w * 0.045f, buildingTop)
            lineTo(buildingLeft + buildingWidth * 0.5f, h * 0.24f)
            lineTo(buildingLeft + buildingWidth + w * 0.045f, buildingTop)
            close()
        }
        drawPath(roof, Color(0xFF382B27))
        drawRect(
            color = Color(0xFF45352C),
            topLeft = Offset(buildingLeft + buildingWidth * 0.76f, h * 0.25f),
            size = Size(w * 0.055f, h * 0.17f),
        )
        drawRect(
            color = Color(0xFFFFCB79),
            topLeft = Offset(buildingLeft + buildingWidth * 0.13f, buildingTop + h * 0.10f),
            size = Size(w * 0.08f, h * 0.10f),
        )
        drawRect(
            color = Color(0xFFFFCB79),
            topLeft = Offset(buildingLeft + buildingWidth * 0.78f, buildingTop + h * 0.10f),
            size = Size(w * 0.08f, h * 0.10f),
        )
        drawLine(
            color = Color(0xFF70452F),
            start = Offset(buildingLeft + buildingWidth * 0.17f, buildingTop + h * 0.15f),
            end = Offset(buildingLeft + buildingWidth * 0.17f, buildingTop + h * 0.25f),
            strokeWidth = w * 0.008f,
        )
        drawLine(
            color = Color(0xFF70452F),
            start = Offset(buildingLeft + buildingWidth * 0.82f, buildingTop + h * 0.15f),
            end = Offset(buildingLeft + buildingWidth * 0.82f, buildingTop + h * 0.25f),
            strokeWidth = w * 0.008f,
        )
        drawRoundRect(
            color = Color(0xFF49342A),
            topLeft = Offset(buildingLeft + buildingWidth * 0.42f, buildingTop + h * 0.22f),
            size = Size(buildingWidth * 0.18f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.012f),
        )

        repeat(3) { index ->
            val barrelWidth = w * 0.07f
            val barrelHeight = h * 0.24f
            val x = w * (0.68f + index * 0.075f)
            val y = h * 0.69f - index * h * 0.015f
            drawRoundRect(
                color = Color(0xFFA96B3F),
                topLeft = Offset(x, y),
                size = Size(barrelWidth, barrelHeight),
                cornerRadius = CornerRadius(barrelWidth * 0.22f),
            )
            drawLine(
                color = Color(0xFF593A2A),
                start = Offset(x + barrelWidth * 0.18f, y + barrelHeight * 0.3f),
                end = Offset(x + barrelWidth * 0.82f, y + barrelHeight * 0.3f),
                strokeWidth = w * 0.006f,
            )
            drawLine(
                color = Color(0xFF593A2A),
                start = Offset(x + barrelWidth * 0.18f, y + barrelHeight * 0.7f),
                end = Offset(x + barrelWidth * 0.82f, y + barrelHeight * 0.7f),
                strokeWidth = w * 0.006f,
            )
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0xD918120E)),
                startY = h * 0.34f,
                endY = h,
            ),
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NavigationTile(
    title: String,
    detail: String,
    artwork: Artwork,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ArtworkIcon(artwork, Modifier.width(38.dp).height(38.dp), MaterialTheme.colorScheme.primary)
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
        Text(label, modifier = Modifier.padding(vertical = 4.dp))
    }
}

@Composable
private fun InfoCard(title: String, detail: String? = null) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
