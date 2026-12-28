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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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

@Composable
fun WhiskeyDistillerApp(database: GameDatabase) {
    val screens = remember { mutableStateListOf(Screen.HOME) }
    var gameId by remember { mutableStateOf<Long?>(null) }
    var revision by remember { mutableStateOf(0) }
    val current = screens.last()
    val game = remember(gameId, revision) { gameId?.let(database::game) }

    fun navigate(screen: Screen) {
        screens.add(screen)
    }

    fun back() {
        if (screens.size > 1) screens.removeAt(screens.lastIndex)
    }

    BackHandler(enabled = screens.size > 1, onBack = ::back)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (current != Screen.HOME) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = ::back) { Text("< Back") }
                Spacer(Modifier.width(8.dp))
                Text(current.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
                            database.nextTurn(game.id)
                            revision++
                        },
                    )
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
                    onAdd = { warehouse, name, barrels, type ->
                        database.addBatch(it.id, warehouse.id, name, barrels, type)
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

@Composable
private fun HomeScreen(
    onNewGame: () -> Unit,
    onLoadGame: () -> Unit,
    onOptions: () -> Unit,
    onAbout: () -> Unit,
) {
    Spacer(Modifier.height(42.dp))
    Text("THE CRAFT OF\nWHISKEY MAKING", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
    Text("Build a distillery. Age your spirit. Make your mark.", style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(24.dp))
    ActionButton("New Game", onNewGame)
    ActionButton("Load Game", onLoadGame)
    OutlinedButton(onClick = onOptions, modifier = Modifier.fillMaxWidth()) { Text("Options") }
    OutlinedButton(onClick = onAbout, modifier = Modifier.fillMaxWidth()) { Text("About") }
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
    Text(game.distilleryName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    InfoCard("Q${game.quarter} ${game.year}", "Available cash  ${money(game.cash)}")
    ActionButton("Events", onEvents)
    ActionButton("Warehouse Management", onWarehouses)
    ActionButton("Batch Management", onBatches)
    ActionButton("Financials", onFinancials)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onOptions, modifier = Modifier.weight(1f)) { Text("Options") }
        OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Save") }
    }
    ActionButton("Next Turn  ->", onNextTurn)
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
    onAdd: (Warehouse, String, Int, String) -> Unit,
) {
    var dialog by remember { mutableStateOf(false) }
    Text("Every barrel costs ${money(GameDatabase.BARREL_COST)} per quarter to store.")
    if (warehouses.isEmpty()) {
        InfoCard("Create a warehouse before starting a batch.")
    } else if (warehouses.none { it.barrelsStored < it.capacity }) {
        InfoCard("All warehouses are full. Create another warehouse before starting a batch.")
    } else {
        Button(onClick = { dialog = true }) { Text("Start a Batch") }
    }
    if (batches.isEmpty()) InfoCard("No batches in production.")
    batches.forEach {
        InfoCard(it.name, "${it.type} | ${it.barrels} barrels | ${it.ageMonths} months | ${it.warehouseName}")
    }
    if (dialog) {
        NewBatchDialog(warehouses, onDismiss = { dialog = false }) { warehouse, name, barrels, type ->
            onAdd(warehouse, name, barrels, type)
            dialog = false
        }
    }
}

@Composable
private fun NewBatchDialog(
    warehouses: List<Warehouse>,
    onDismiss: () -> Unit,
    onCreate: (Warehouse, String, Int, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var barrelsText by remember { mutableStateOf("10") }
    var type by remember { mutableStateOf("BOURBON") }
    var warehouse by remember { mutableStateOf(warehouses.first()) }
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
                    (barrelsText.toIntOrNull() ?: Int.MAX_VALUE) <= warehouse.capacity - warehouse.barrelsStored,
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
