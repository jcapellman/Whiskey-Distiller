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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    MARKETING("Marketing"),
    COMPETITIONS("Competitions"),
    INDUSTRY("Industry standings"),
    LINEAGES("Release lineages"),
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
    Screen.MARKETING -> Artwork.MARKETING
    Screen.COMPETITIONS -> Artwork.COMPETITION
    Screen.INDUSTRY -> Artwork.INDUSTRY
    Screen.LINEAGES -> Artwork.LINEAGE
    Screen.EVENTS -> Artwork.EVENTS
    Screen.FINANCIALS -> Artwork.FINANCIALS
    Screen.OPTIONS -> Artwork.SETTINGS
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
                    TextButton(onClick = ::back, enabled = screens.size > 1) { Text("‹  BACK") }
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
                        screens.clear()
                        navigate(Screen.DASHBOARD)
                    },
                )
                Screen.LOAD_GAME -> LoadGameScreen(database.games()) { selected ->
                    gameId = selected.id
                    revision++
                    screens.clear()
                    navigate(Screen.DASHBOARD)
                }
                Screen.DASHBOARD -> {
                    if (game == null) {
                        Text("This saved game is no longer available.")
                        OutlinedButton(onClick = ::back) { Text("Return") }
                    } else {
                        val business = database.businessState(game.id)
                        if (business.outcome.isNotEmpty()) {
                            InfoCard("Game over", business.outcome)
                            ActionButton("Return to main menu", {
                                gameId = null
                                screens.clear()
                                navigate(Screen.HOME)
                            })
                        } else {
                            DashboardScreen(
                                game = game,
                                storageCost = database.quarterlyOperatingCost(game.id),
                                standings = database.standings(game.id),
                                business = business,
                                buyout = database.buyoutOffer(game.id),
                                onWarehouses = { navigate(Screen.WAREHOUSES) },
                                onBatches = { navigate(Screen.BATCHES) },
                                onMarketing = { navigate(Screen.MARKETING) },
                                onCompetitions = { navigate(Screen.COMPETITIONS) },
                                onIndustry = { navigate(Screen.INDUSTRY) },
                                onLineages = { navigate(Screen.LINEAGES) },
                                onEvents = { navigate(Screen.EVENTS) },
                                onFinancials = { navigate(Screen.FINANCIALS) },
                                onSave = { navigate(Screen.SAVE) },
                                onOptions = { navigate(Screen.OPTIONS) },
                                onNextTurn = {
                                    database.nextTurn(game.id)
                                    revision++
                                },
                                onAcceptBuyout = { buyer -> database.acceptBuyout(game.id, buyer.game.id); revision++ },
                            )
                        }
                    }
                }
                Screen.WAREHOUSES -> game?.let {
                    WarehouseScreen(
                        warehouses = database.warehouses(it.id),
                        cash = it.cash,
                        onProtect = { warehouse, action ->
                            database.protectWarehouse(it.id, warehouse.id, action)
                            revision++
                        },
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
                        releases = database.releases(it.id),
                        cash = it.cash,
                        quarter = it.quarter,
                        campaignActive = it.campaignActive,
                        business = database.businessState(it.id),
                        recipes = database.recipes(it.id),
                        onRetire = { batch -> database.retireBatch(it.id, batch.id); revision++ },
                        onAdd = { warehouse, name, barrels, type, grade, cask ->
                            database.addBatch(it.id, warehouse.id, name, barrels, type, grade, cask)
                            revision++
                        },
                        onRelease = { batch, proof, price, special ->
                            database.releaseBatch(it.id, batch.id, proof, price, special)
                            revision++
                        },
                        onPrice = { release, price ->
                            database.priceRelease(it.id, release.id, price)
                            revision++
                        },
                        onFunding = {
                            database.emergencyFunding(it.id)
                            revision++
                        },
                    )
                }
                Screen.MARKETING -> game?.let {
                    MarketingScreen(it, database.releases(it.id)) {
                        database.startCampaign(it.id)
                        revision++
                    }
                }
                Screen.COMPETITIONS -> game?.let {
                    CompetitionScreen(it, database.releases(it.id)) { release ->
                        val won = database.enterCompetition(it.id, release.id)
                        revision++
                        won
                    }
                }
                Screen.INDUSTRY -> game?.let {
                    val standings = database.standings(it.id)
                    IndustryScreen(it, standings,
                        standings.associate { company -> company.game.id to database.warehouses(company.game.id) },
                        standings.associate { company -> company.game.id to database.batches(company.game.id) }) { rival ->
                        database.acquireRival(it.id, rival.game.id)
                        revision++
                    }
                }
                Screen.LINEAGES -> game?.let {
                    LineageScreen(database.recipes(it.id), database.warehouses(it.id), it.cash,
                        database.businessState(it.id).productionFactor) { recipe, warehouse, barrels ->
                        database.repeatRecipe(it.id, recipe.id, warehouse.id, barrels)
                        revision++
                    }
                }
                Screen.EVENTS -> game?.let { EventScreen(database.events(it.id)) }
                Screen.FINANCIALS -> game?.let {
                    FinancialScreen(database.ledger(it.id), database.businessState(it.id).debt, it.cash,
                        onRepay = { database.repayFunding(it.id); revision++ },
                        onLoan = { amount -> database.takeLoan(it.id, amount); revision++ })
                }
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
    Text("Start with ${money(GameDatabase.STARTING_CASH)} and grow your whiskey business one quarter at a time.")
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
    storageCost: Double,
    standings: List<Standing>,
    business: BusinessState,
    buyout: Standing?,
    onWarehouses: () -> Unit,
    onBatches: () -> Unit,
    onMarketing: () -> Unit,
    onCompetitions: () -> Unit,
    onIndustry: () -> Unit,
    onLineages: () -> Unit,
    onEvents: () -> Unit,
    onFinancials: () -> Unit,
    onSave: () -> Unit,
    onOptions: () -> Unit,
    onNextTurn: () -> Unit,
    onAcceptBuyout: (Standing) -> Unit,
) {
    var confirmBuyout by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.BottomStart) {
        DistilleryArtwork(height = 120.dp)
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
    val player = standings.first { it.game.id == game.id }
    val share = if (standings.sumOf { it.sales } > 0) 100 * player.sales / standings.sumOf { it.sales } else 0.0
    HelpSummary("Rank ${standings.indexOf(player) + 1} / ${standings.size}", "Net worth ${money(player.netWorth)}",
        "Rank compares cash, conservatively valued assets and brands, less maintenance and debt. Four-quarter operating cash flow: ${money(player.profit)}. Sales share: ${"%.1f".format(share)}%. Reputation: ${player.reputation}/100.")
    Text("YOUR DISTILLERY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationTile("Warehouses", "Store and age barrels", onWarehouses, Modifier.weight(1f))
        NavigationTile("Batches", "Craft and bottle spirits", onBatches, Modifier.weight(1f))
    }
    ActionButton("Advance to Next Quarter  →", onNextTurn)
    HelpSummary("Next quarter", "Operating costs ${money(storageCost)}",
        "Advancing acts immediately. Batches age three months, then bottled inventory sells into a limited market. Sales may offset operating costs; distribution costs ${money(DISTRIBUTION_COST_PER_CASE)} per case. Risks can change the forecast.")
    if (business.negativeQuarters > 0) Text(
        "${business.negativeQuarters} consecutive negative quarters. Three ends the game; loans are available in Financials.",
        color = MaterialTheme.colorScheme.error,
    )
    if (buyout != null) {
        InfoCard("Buyout offer", "${buyout.game.distilleryName} offers ${money(player.acquisitionPrice)} for your distillery. Accepting ends the game.")
        OutlinedButton(onClick = { confirmBuyout = true }) { Text("Review buyout offer") }
        if (confirmBuyout) AlertDialog(
            onDismissRequest = { confirmBuyout = false },
            title = { Text("Sell your distillery?") },
            text = { Text("Accept ${buyout.game.distilleryName}'s ${money(player.acquisitionPrice)} offer and end this game?") },
            confirmButton = { TextButton(onClick = { confirmBuyout = false; onAcceptBuyout(buyout) }) { Text("Sell and end game") } },
            dismissButton = { TextButton(onClick = { confirmBuyout = false }) { Text("Keep playing") } },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationTile("Events", "Quarterly updates", onEvents, Modifier.weight(1f))
        NavigationTile("Financials", "Review your books", onFinancials, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationTile("Marketing", if (game.campaignActive) "Campaign scheduled" else "Promote releases", onMarketing, Modifier.weight(1f))
        NavigationTile("Competitions", "Enter for awards", onCompetitions, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationTile("Industry", "Compare and acquire", onIndustry, Modifier.weight(1f))
        NavigationTile("Lineages", "Produce the next edition", onLineages, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onOptions, modifier = Modifier.weight(1f)) { Text("Options") }
        OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Save") }
    }
    if (business.demandQuarters > 0) InfoCard("Changing tastes", "${business.demandType} demand is down 20% for ${business.demandQuarters} more quarters.")
    if (business.costQuarters > 0) InfoCard("Supply shock", "Production costs are up 20% for ${business.costQuarters} more quarters.")
    if (business.weatherQuarters > 0) InfoCard("Weather disruption", "Barrel storage is up 20% for ${business.weatherQuarters} more quarters.")
    if (game.cash < storageCost) {
        Text("Operating costs exceed your cash. Bottled sales may offset them; otherwise you will be in debt.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun WarehouseScreen(
    warehouses: List<Warehouse>,
    cash: Double,
    onProtect: (Warehouse, String) -> Unit,
    onAdd: (String, Int) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var capacity by remember { mutableStateOf(50) }
    var expanded by remember { mutableStateOf(false) }

    HelpSummary("Warehouse protection", "Maintain, upgrade, insure.",
        "Condition falls 2 points per quarter. Below 40 increases fire and structural risk; at 20 or below new batches are blocked. Safety upgrades reduce those risks and fire losses. Insurance pays 75% of combined emergency work and conservatively valued lost stock; premiums are quarterly.\n\nAnnual game-tuning baselines: casks 15%, weather 10%, tastes 12%, supply 10%, structural damage 1%, fire 0.5%. Eligibility and protection reduce actual frequency, with two quiet quarters after an incident. These are not real-world forecasts.")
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
        enabled = name.isNotBlank() && cash >= warehouseCost(capacity),
    ) { Text("Create Warehouse") }
    Text("Construction ${money(warehouseCost(capacity))} · overhead ${money(capacity * WAREHOUSE_OVERHEAD_PER_BARREL)} per quarter")
    Text("Your Warehouses", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    if (warehouses.isEmpty()) InfoCard("No warehouses yet.")
    warehouses.forEach {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(it.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${it.barrelsStored} / ${it.capacity} barrels · condition ${it.condition}/100")
                LinearProgressIndicator(progress = { it.barrelsStored.toFloat() / it.capacity }, modifier = Modifier.fillMaxWidth())
                if (it.condition <= 20) Text("Repair required: production blocked", color = MaterialTheme.colorScheme.error)
                else if (it.condition < 40) Text("Low condition: increased risk", color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { onProtect(it, "Repair") }, enabled = it.condition < 100 && cash >= maintenanceCost(it.capacity)) {
                    Text("Repair: ${money(maintenanceCost(it.capacity))}")
                }
                OutlinedButton(onClick = { onProtect(it, "Safety") }, enabled = !it.safety && cash >= it.capacity * SAFETY_COST_PER_CAPACITY) {
                    Text(if (it.safety) "Safety installed" else "Safety: ${money(it.capacity * SAFETY_COST_PER_CAPACITY)}")
                }
                OutlinedButton(onClick = { onProtect(it, "Insurance") }) {
                    Text(if (it.insured) "Cancel insurance" else "Insure: ${money(it.capacity * INSURANCE_PER_CAPACITY)}/quarter")
                }
            }
        }
    }
}

@Composable
private fun BatchScreen(
    warehouses: List<Warehouse>,
    batches: List<Batch>,
    releases: List<BottledRelease>,
    cash: Double,
    quarter: Int,
    campaignActive: Boolean,
    business: BusinessState,
    recipes: List<ReleaseRecipe>,
    onRetire: (Batch) -> Unit,
    onAdd: (Warehouse, String, Int, String, ProductionGrade, Cask) -> Unit,
    onRelease: (Batch, Int, Double, Boolean) -> Unit,
    onPrice: (BottledRelease, Double) -> Unit,
    onFunding: () -> Unit,
) {
    var dialog by remember { mutableStateOf(false) }
    var releasing by remember { mutableStateOf<Batch?>(null) }
    var confirmingFunding by remember { mutableStateOf(false) }
    HelpSummary("Maturation", "Age for quality. Bottle for cash.",
        "Choose grain quality and cask style, then balance aging against ${money(GameDatabase.BARREL_COST)} per barrel each quarter. Fresh oak adds up to 30 quality points; refill adds up to 45, but takes longer. Bottling frees storage and freezes quality; cash arrives as cases sell.")
    HelpSummary("Market outlook", "${spiritTypes[quarter % 4]} leads next quarter.",
        "Higher prices slow sales. Releases of the same spirit share a limited market, oldest first. Forecast demand is not guaranteed sales.")
    if (campaignActive) InfoCard("Campaign scheduled", "Next-quarter demand forecasts include your marketing boost.")
    Text("Available cash: ${money(cash)}", fontWeight = FontWeight.Bold)
    if (warehouses.isEmpty()) {
        InfoCard("Create a warehouse before starting a batch.")
    } else if (warehouses.none { it.barrelsStored < it.capacity && it.condition > 20 }) {
        InfoCard("No usable warehouse space. Repair a damaged warehouse or build another.")
    } else {
        Button(onClick = { dialog = true }, enabled = cash >= GameDatabase.PRODUCTION_COST) { Text("Start a Batch") }
        if (cash < GameDatabase.PRODUCTION_COST) Text("Bottle a batch and advance a quarter to earn sales for production.")
    }
    if (cash < GameDatabase.PRODUCTION_COST && batches.isEmpty() && releases.none { it.inventory > 0 }) {
        InfoCard("Out of working capital?", "Emergency funding restores cash to ${money(GameDatabase.EMERGENCY_CASH)} as debt. It costs 1% interest per quarter and reduces net worth.")
        OutlinedButton(onClick = { confirmingFunding = true }) { Text("Request emergency funding") }
    }
    if (batches.isEmpty()) InfoCard("No batches in production.")
    batches.forEach {
        val breakdown = qualityBreakdown(it.baseQuality, it.ageMonths, it.type, it.cask)
        val peak = peakMonths(it.type, it.cask)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text(it.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${it.type} · ${it.barrels} barrels · ${it.ageMonths} months", style = MaterialTheme.typography.bodyMedium)
                        Text(it.warehouseName, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Quality: ${it.quality}/100 · ${it.productionGrade.label}", fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(
                    progress = { it.quality / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                HelpSummary("Quality breakdown", "${it.ageMonths} / $peak months to peak",
                    "Starting ${breakdown.base} + maturation ${breakdown.maturation} - oak ${breakdown.oakPenalty}, limited to 1-100.\n${it.cask.label}\nNext quarter: ${spiritQuality(it.baseQuality, it.ageMonths + 3, it.type, it.cask)}/100.\nStorage: ${money(it.barrels * GameDatabase.BARREL_COST)} per quarter.")
                Text(
                    if (it.ageMonths < peak) {
                        "Peak in ${peak - it.ageMonths} months ($peak months total)."
                    } else if (it.ageMonths == peak) {
                        "At peak maturation ($peak months). The oak penalty begins next quarter."
                    } else {
                        "Past peak by ${it.ageMonths - peak} months. The oak penalty rises by 1 point each quarter."
                    },
                )
                Text("Remaining spirit: ${"%.1f".format(100 * remainingSpirit(it.ageMonths, it.type, it.yieldFactor))}% · ${maturedYield(it.barrels, 100, it.ageMonths, it.type, it.yieldFactor)} cases at 100 proof")
                recipes.firstOrNull { recipe -> recipe.id == it.recipeId }?.let { recipe ->
                    Text("Lineage: ${recipe.name}, edition ${it.edition}. Target ${recipe.targetAge} months, ${recipe.proof} proof.")
                }
                OutlinedButton(onClick = { releasing = it }) { Text("Bottle a release") }
                if (maturedYield(it.barrels, 80, it.ageMonths, it.type, it.yieldFactor) == 0) {
                    OutlinedButton(onClick = { onRetire(it) }) { Text("Retire depleted batch") }
                }
            }
        }
    }
    if (dialog) {
        NewBatchDialog(warehouses, cash, business.productionFactor, onDismiss = { dialog = false }) { warehouse, name, barrels, type, grade, cask ->
            onAdd(warehouse, name, barrels, type, grade, cask)
            dialog = false
        }
    }
    releasing?.let { batch ->
        BottleDialog(batch, quarter, cash, campaignActive, recipes.firstOrNull { it.id == batch.recipeId }, business, onDismiss = { releasing = null }) { proof, price, special ->
            onRelease(batch, proof, price, special)
            releasing = null
        }
    }
    Text("Bottled releases", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    if (releases.isEmpty()) InfoCard("No bottled releases yet.", "Bottle a batch to bring your spirit to market.")
    releases.forEach { release ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(release.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                release.recipeId?.let { id ->
                    recipes.firstOrNull { recipe -> recipe.id == id }?.let { recipe -> Text("${recipe.name} · Edition ${release.edition}") }
                }
                Text("${release.type} · quality ${release.quality}/100 · ${release.proof} proof")
                if (release.special) Text("SPECIAL RELEASE", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                if (release.awardActive) Text("AWARD BOOST NEXT QUARTER", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("${release.inventory} cases remaining · ${money(release.price)} per case · earned ${money(release.revenue)}")
                if (release.inventory > 0) {
                    val demand = quarterlyDemand(release.quality, release.proof, release.price, marketFactor(release.type, quarter % 4 + 1) * business.demandFactor(release.type), release.special, campaignActive, release.awardActive, release.inheritedPopularity)
                    Text("Next-quarter demand: up to ${minOf(release.inventory, demand)} cases before shared market limits.")
                    val suggested = suggestedPrice(release.quality, release.proof, release.special)
                    PriceChoices(release.price, suggested) { tier -> onPrice(release, tierPrice(suggested, tier)) }
                } else {
                    Text("Sold out")
                }
            }
        }
    }
    if (confirmingFunding) {
        AlertDialog(
            onDismissRequest = { confirmingFunding = false },
            title = { Text("Request emergency funding?") },
            text = { Text("Your cash will be restored to ${money(GameDatabase.EMERGENCY_CASH)} as a loan. Interest is 1% per quarter. Repay it from Financials.") },
            confirmButton = { TextButton(onClick = { onFunding(); confirmingFunding = false }) { Text("Request funding") } },
            dismissButton = { TextButton(onClick = { confirmingFunding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NewBatchDialog(
    warehouses: List<Warehouse>,
    cash: Double,
    productionFactor: Double,
    onDismiss: () -> Unit,
    onCreate: (Warehouse, String, Int, String, ProductionGrade, Cask) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var barrelsText by remember { mutableStateOf("1") }
    var type by remember { mutableStateOf("BOURBON") }
    var grade by remember { mutableStateOf(ProductionGrade.STANDARD) }
    var cask by remember { mutableStateOf(Cask.FRESH_OAK) }
    var warehouse by remember { mutableStateOf(warehouses.first { it.barrelsStored < it.capacity && it.condition > 20 }) }
    var choosingWarehouse by remember { mutableStateOf(false) }
    var choosingType by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start a Batch") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Batch name") }, singleLine = true)
                OutlinedTextField(
                    barrelsText,
                    { barrelsText = it.filter(Char::isDigit) },
                    label = { Text("Number of barrels") },
                    singleLine = true,
                )
                val barrels = barrelsText.toIntOrNull()
                if (barrels != null && barrels > 0) {
                    Text("Production: ${money(barrels * grade.cost * productionFactor)} · Quarterly storage: ${money(barrels * GameDatabase.BARREL_COST)}")
                    if (barrels * grade.cost * productionFactor > cash) Text("Not enough cash.", color = MaterialTheme.colorScheme.error)
                }
                ChoiceMenu("Production: ${grade.label}", ProductionGrade.entries.map { "${it.label}: ${money(it.cost)}/barrel" }) {
                    grade = ProductionGrade.entries[it]
                }
                HelpSummary("Production quality", "${grade.quality - 5}-${grade.quality + 5}/100",
                    "Careful cuts cost more but improve starting quality. Every new batch has fresh quality variation, including lineage editions.")
                ChoiceMenu(cask.label, Cask.entries.map { it.label }) { cask = Cask.entries[it] }
                HelpSummary("Cask maturation", "Peak ${peakMonths(type, cask)} months",
                    "${if (cask == Cask.REFILL) "+45" else "+30"} quality points at peak. Afterward, oak removes 1 point per quarter. Remaining volume also declines while aging.")
                Column {
                    Box {
                        OutlinedButton(onClick = { choosingType = true }) { Text("Type: $type") }
                        DropdownMenu(expanded = choosingType, onDismissRequest = { choosingType = false }) {
                            spiritTypes.forEach { value ->
                                DropdownMenuItem(text = { Text(value) }, onClick = { type = value; choosingType = false })
                            }
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { choosingWarehouse = true }) {
                            Text("Warehouse: ${warehouse.name}")
                        }
                        DropdownMenu(expanded = choosingWarehouse, onDismissRequest = { choosingWarehouse = false }) {
                            warehouses.filter { it.barrelsStored < it.capacity && it.condition > 20 }.forEach { value ->
                                DropdownMenuItem(text = { Text(value.name) }, onClick = { warehouse = value; choosingWarehouse = false })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(warehouse, name.trim(), barrelsText.toInt(), type, grade, cask) },
                enabled = name.isNotBlank() &&
                    (barrelsText.toIntOrNull() ?: 0) > 0 &&
                    (barrelsText.toIntOrNull() ?: Int.MAX_VALUE) <= warehouse.capacity - warehouse.barrelsStored &&
                    (barrelsText.toIntOrNull() ?: Int.MAX_VALUE) * grade.cost * productionFactor <= cash &&
                    warehouse.condition > 20,
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChoiceMenu(label: String, choices: List<String>, onChoose: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(label) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            choices.forEachIndexed { index, choice ->
                DropdownMenuItem(text = { Text(choice) }, onClick = { onChoose(index); expanded = false })
            }
        }
    }
}

@Composable
private fun PriceChoices(price: Double, suggested: Double, onChoose: (PriceTier) -> Unit) {
    ChoiceMenu("Case price: ${money(price)}", PriceTier.entries.map { tier ->
        "${tier.label}: ${money(tierPrice(suggested, tier))}"
    }) { onChoose(PriceTier.entries[it]) }
}

@Composable
private fun BottleDialog(
    batch: Batch,
    quarter: Int,
    cash: Double,
    campaignActive: Boolean,
    recipe: ReleaseRecipe?,
    business: BusinessState,
    onDismiss: () -> Unit,
    onBottle: (Int, Double, Boolean) -> Unit,
) {
    var proof by remember(batch.id) { mutableStateOf(recipe?.proof ?: 100) }
    var priceTier by remember(batch.id) { mutableStateOf(PriceTier.STANDARD) }
    var special by remember(batch.id) { mutableStateOf(false) }
    val quality = bottledQuality(batch.quality, batch.ageMonths, proof)
    val specialCost = batch.barrels * SPECIAL_RELEASE_COST_PER_BARREL
    val eligible = specialReleaseEligible(batch.ageMonths, quality)
    val suggested = suggestedPrice(quality, proof, special)
    val price = tierPrice(suggested, priceTier)
    val inventory = maturedYield(batch.barrels, proof, batch.ageMonths, batch.type, batch.yieldFactor)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bottle ${batch.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceMenu("Bottling proof: $proof", listOf("80 proof", "100 proof", "120 proof")) {
                    proof = listOf(80, 100, 120)[it]
                }
                HelpSummary("Proof", "$proof proof · $inventory cases",
                    "Higher proof yields fewer twelve-bottle cases. Spirit below 12 months loses 12 quality points at 120 proof. Bottling removes the batch from storage and freezes quality.")
                Text("Quality: $quality/100 · $inventory twelve-bottle cases")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(checked = special, onCheckedChange = { special = it }, enabled = eligible && cash >= specialCost)
                    Text("Special release")
                }
                HelpSummary("Special release", "${money(specialCost)} · ${if (eligible) "eligible" else "not yet eligible"}",
                    "Requires $SPECIAL_RELEASE_MIN_MONTHS months and $SPECIAL_RELEASE_MIN_QUALITY quality. Raises suggested price and equivalent-tier demand by 25%. The fee is paid immediately.")
                if (eligible && cash < specialCost) Text("Not enough cash for a special release.", color = MaterialTheme.colorScheme.error)
                PriceChoices(price, suggested) { priceTier = it }
                Text("Potential gross if sold out: ${money(inventory * price)}. Not paid upfront.")
                val demand = quarterlyDemand(quality, proof, price, marketFactor(batch.type, quarter % 4 + 1) * business.demandFactor(batch.type), special, campaignActive)
                Text("Next-quarter demand: up to ${minOf(inventory, demand)} cases before shared market limits. Lower prices sell faster.")
            }
        },
        confirmButton = { TextButton(onClick = { onBottle(proof, price, special) }, enabled = inventory > 0) { Text("Bottle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MarketingScreen(game: Game, releases: List<BottledRelease>, onStart: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val inventory = releases.sumOf { it.inventory.toLong() }
    HelpSummary("Campaign", "${money(CAMPAIGN_COST)} · one quarter",
        "Increase next quarter's demand and your market limit by 50%. The campaign ends after that quarter; the world's shared limit still applies and sales are not guaranteed.")
    InfoCard("Your market", "$inventory cases available · ${money(game.cash)} cash. Releases of the same spirit share the market, oldest first.")
    when {
        game.campaignActive -> InfoCard("Campaign scheduled", "Your next quarter's sales forecast includes the boost.")
        inventory == 0L -> InfoCard("No bottled inventory", "Bottle a release before scheduling a campaign.")
        game.cash < CAMPAIGN_COST -> InfoCard("Insufficient cash", "A campaign costs ${money(CAMPAIGN_COST)}.")
        else -> ActionButton("Schedule campaign", { confirming = true })
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Schedule marketing?") },
            text = { Text("Spend ${money(CAMPAIGN_COST)} now to promote bottled releases next quarter?") },
            confirmButton = { TextButton(onClick = { onStart(); confirming = false }) { Text("Schedule") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CompetitionScreen(game: Game, releases: List<BottledRelease>, onEnter: (BottledRelease) -> Boolean) {
    var entry by remember { mutableStateOf<BottledRelease?>(null) }
    var result by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val available = releases.filter { it.inventory > 0 }
    val turn = competitionTurn(game.year, game.quarter)
    HelpSummary("Competition rules", "${money(COMPETITION_ENTRY_COST)} per entry",
        "Enter a bottled release once per quarter. Higher quality improves its chance of winning. Winners gain 50% demand next quarter alongside marketing; shared market limits still apply. The fee is paid even if you lose.")
    Text("Available cash: ${money(game.cash)}", fontWeight = FontWeight.Bold)
    if (available.isEmpty()) InfoCard("No bottled inventory", "Bottle a batch to enter a competition.")
    available.forEach { release ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(release.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${release.type} · quality ${release.quality}/100 · ${release.inventory} cases")
                Text("Chance of an award: ${competitionChance(release.quality)}%")
                when {
                    release.lastCompetitionTurn == turn -> Text(if (release.awardActive) "Award won; boost applies next quarter." else "Already entered this quarter.")
                    game.cash < COMPETITION_ENTRY_COST -> Text("Not enough cash for the entry fee.", color = MaterialTheme.colorScheme.error)
                    else -> OutlinedButton(onClick = { entry = release }) { Text("Enter competition") }
                }
            }
        }
    }
    entry?.let { release ->
        AlertDialog(
            onDismissRequest = { entry = null },
            title = { Text("Enter ${release.name}?") },
            text = { Text("Pay ${money(COMPETITION_ENTRY_COST)} for a ${competitionChance(release.quality)}% chance of winning. The result is immediate and the fee is non-refundable.") },
            confirmButton = {
                TextButton(onClick = {
                    result = release.name to onEnter(release)
                    entry = null
                }) { Text("Enter") }
            },
            dismissButton = { TextButton(onClick = { entry = null }) { Text("Cancel") } },
        )
    }
    result?.let { (name, won) ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text(if (won) "Award won!" else "No award this time") },
            text = { Text(if (won) "$name gains 50% demand next quarter." else "$name can enter again next quarter.") },
            confirmButton = { TextButton(onClick = { result = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun EventScreen(events: List<GameEvent>) {
    if (events.isEmpty()) InfoCard("No events yet. Advance a turn to see what happens at your distillery.")
    events.forEach { InfoCard(it.date, it.description) }
}

@Composable
private fun FinancialScreen(entries: List<LedgerEntry>, debt: Double, cash: Double, onRepay: () -> Unit, onLoan: (Double) -> Unit) {
    HelpSummary("Bank credit", "${money(LOAN_LIMIT - debt)} available",
        "Borrow up to ${money(LOAN_LIMIT)} total, including emergency funding. Interest is 1% per quarter. Debt reduces net worth; repay the full balance when affordable. Three consecutive negative quarter-end balances end the game.")
    listOf(50_000.0, 100_000.0, 250_000.0).forEach { amount ->
        OutlinedButton(onClick = { onLoan(amount) }, enabled = debt + amount <= LOAN_LIMIT) { Text("Borrow ${money(amount)}") }
    }
    if (debt > 0) {
        InfoCard("Funding debt", "${money(debt)} outstanding · ${money(debt * 0.01)} quarterly interest")
        OutlinedButton(onClick = onRepay, enabled = cash >= debt) { Text("Repay funding") }
    }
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
    DistilleryPhoto(Modifier.fillMaxWidth().height(height))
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val artwork = when (title) {
                "Warehouses" -> Artwork.WAREHOUSE
                "Batches" -> Artwork.BATCH
                "Events" -> Artwork.EVENTS
                "Financials" -> Artwork.FINANCIALS
                "Marketing" -> Artwork.MARKETING
                "Competitions" -> Artwork.COMPETITION
                "Industry" -> Artwork.INDUSTRY
                else -> Artwork.LINEAGE
            }
            BannerMark(artwork, Modifier.width(32.dp).height(32.dp), MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (title == "Marketing" && detail == "Campaign scheduled") Text("Scheduled", style = MaterialTheme.typography.labelSmall)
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
