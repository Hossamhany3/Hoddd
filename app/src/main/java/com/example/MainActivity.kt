package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.*
import com.example.ui.AppViewModel
import com.example.ui.theme.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.drawBehind
import java.util.Locale
import java.text.DecimalFormat

// Decimal Formatter
val moneyFormat = DecimalFormat("#,##0.00")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainScreen()
                    }
                }
            }
        }
    }
}

// Global Help Functions
fun openWhatsAppRemote(context: Context, phone: String, message: String) {
    try {
        val sanitized = phone.trim().replace("+", "").replace(" ", "")
        val formattedPhone = if (sanitized.startsWith("0")) {
            "20" + sanitized.substring(1)
        } else if (!sanitized.startsWith("2")) {
            "20" + sanitized
        } else {
            sanitized
        }
        val encodedMsg = Uri.encode(message)
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$formattedPhone&text=$encodedMsg")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "تعذر فتح واتساب. تأكد من تثبيته وغياب القيود.", Toast.LENGTH_LONG).show()
    }
}

enum class Section(val title: String) {
    PROFIT("الأرباح"),
    MERCHANTS("التجار"),
    INSTALLMENTS("الأقساط"),
    TREASURY("الخزينة"),
    ALERTS("التنبيهات")
}

@Composable
fun MainScreen(viewModel: AppViewModel = viewModel()) {
    var activeSection by remember { mutableStateOf(Section.PROFIT) }
    val context = LocalContext.current

    // Gather Live Flows from ViewModel
    val productsList by viewModel.products.collectAsStateWithLifecycle()
    val merchantsList by viewModel.merchants.collectAsStateWithLifecycle()
    val merchantTxsList by viewModel.merchantTransactions.collectAsStateWithLifecycle()
    val installmentsList by viewModel.installmentPlans.collectAsStateWithLifecycle()
    val scheduleItemsList by viewModel.installmentScheduleItems.collectAsStateWithLifecycle()
    val treasuryTxsList by viewModel.treasuryTransactions.collectAsStateWithLifecycle()
    val treasuryConfigVal by viewModel.treasuryConfig.collectAsStateWithLifecycle()

    // Calculate Dynamic Treasury Net Safe Balance
    val openingCapital = treasuryConfigVal?.openingBalance ?: 0.0
    val totalInflows = treasuryTxsList.filter { it.type == "INFLOW" }.sumOf { it.amount }
    val totalOutflows = treasuryTxsList.filter { it.type == "OUTFLOW" }.sumOf { it.amount }
    val totalWithdrawals = treasuryTxsList.filter { it.type == "WITHDRAWAL" }.sumOf { it.amount }
    val netSafeBalance = openingCapital + totalInflows - totalOutflows - totalWithdrawals

    // Alerts count for badge
    val activeAlerts = viewModel.getAlerts(
        installmentsList,
        scheduleItemsList,
        merchantsList,
        merchantTxsList
    )

    Scaffold(
        topBar = {
            TopAppBarCustom(netSafeBalance = netSafeBalance, alertsCount = activeAlerts.size)
        },
        bottomBar = {
            NavigationBarCustom(
                activeSection = activeSection,
                onSelected = { activeSection = it },
                alertsCount = activeAlerts.size
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            AnimatedContent(
                targetState = activeSection,
                transitionSpec = {
                    slideInVertically { height -> height/2 } + fadeIn() togetherWith
                    slideOutVertically { height -> -height/2 } + fadeOut()
                },
                label = "SectionChange"
            ) { section ->
                when (section) {
                    Section.PROFIT -> ProfitScreen(
                        products = productsList,
                        onAddUpdate = { id, name, buy, exp, sell, date ->
                            viewModel.saveProduct(id, name, buy, exp, sell, date)
                        },
                        onDelete = { viewModel.deleteProduct(it) },
                        viewModel = viewModel
                    )

                    Section.MERCHANTS -> MerchantsScreen(
                        merchants = merchantsList,
                        onAdd = { name, phone, grace, date ->
                            viewModel.saveMerchant(name, phone, grace, date)
                        },
                        onDelete = { viewModel.deleteMerchant(it) },
                        merchantTxs = merchantTxsList,
                        onAddTx = { id, name, type, amount, date, notes ->
                            viewModel.addMerchantTransaction(id, name, type, amount, date, notes)
                        },
                        onDeleteTx = { viewModel.deleteMerchantTransaction(it) },
                        viewModel = viewModel
                    )

                    Section.INSTALLMENTS -> InstallmentsScreen(
                        plans = installmentsList,
                        scheduleItems = scheduleItemsList,
                        onAddPlan = { name, phone, sell, down, months, interest, date ->
                            viewModel.saveInstallmentPlan(name, phone, sell, down, months, interest, date)
                        },
                        onDeletePlan = { viewModel.deleteInstallmentPlan(it) },
                        onCollect = { item, name, paidNew, date ->
                            viewModel.collectInstallment(item, name, paidNew, date)
                        },
                        viewModel = viewModel
                    )

                    Section.TREASURY -> TreasuryScreen(
                        openingBalance = openingCapital,
                        treasuryTxs = treasuryTxsList,
                        netSafeBalance = netSafeBalance,
                        onSaveOpening = { viewModel.saveOpeningBalance(it) },
                        onAddManual = { type, amount, date, notes ->
                            viewModel.addManualTreasuryTransaction(type, amount, date, notes)
                        },
                        onDeleteManual = { viewModel.deleteManualTreasuryTransaction(it) },
                        viewModel = viewModel
                    )

                    Section.ALERTS -> AlertsScreen(
                        alerts = activeAlerts,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------
// Shared Component: Customized App Bar & Bottom Navigation
// ----------------------------------------------------------------

@Composable
fun TopAppBarCustom(netSafeBalance: Double, alertsCount: Int) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, CharcoalLight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left Group: Logo and title & subtitle info
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Logo Container: rounded-2xl bg-[#D3E3FD] (GeoBlueBadge)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GeoBlueBadge),
                    contentAlignment = Alignment.Center
                ) {
                    Text("📊", fontSize = 18.sp)
                }

                // Title and Subtitle Block
                Column {
                    Text(
                        text = "المحاسب الذكي",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = GeoTextDark
                    )
                    Text(
                        text = "الإدارة المالية المتكاملة",
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = GeoTextSlate
                    )
                }
            }

            // Right Group: Treasury balance badge & Notification
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Treasury pill
                Card(
                    colors = CardDefaults.cardColors(containerColor = GeoBlueLightBg),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الخزنة: ",
                            fontSize = 11.sp,
                            color = GeoBlueDeepText,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${moneyFormat.format(netSafeBalance)} ج.م",
                            fontSize = 12.sp,
                            color = GeoBlueDeepText,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Custom notification icon with red badge
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PureWhite)
                        .border(BorderStroke(1.dp, CharcoalLight), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔔", fontSize = 18.sp)
                    if (alertsCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CrimsonRed)
                                .align(Alignment.TopEnd)
                                .offset(x = 1.dp, y = (-1).dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NavigationBarCustom(
    activeSection: Section,
    onSelected: (Section) -> Unit,
    alertsCount: Int
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        NavigationBarItem(
            modifier = Modifier.testTag("nav_profit"),
            selected = activeSection == Section.PROFIT,
            onClick = { onSelected(Section.PROFIT) },
            label = { Text(Section.PROFIT.title, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) }
        )
        NavigationBarItem(
            modifier = Modifier.testTag("nav_merchants"),
            selected = activeSection == Section.MERCHANTS,
            onClick = { onSelected(Section.MERCHANTS) },
            label = { Text(Section.MERCHANTS.title, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            icon = { Icon(Icons.Default.Person, contentDescription = null) }
        )
        NavigationBarItem(
            modifier = Modifier.testTag("nav_installments"),
            selected = activeSection == Section.INSTALLMENTS,
            onClick = { onSelected(Section.INSTALLMENTS) },
            label = { Text(Section.INSTALLMENTS.title, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            icon = { Icon(Icons.Default.DateRange, contentDescription = null) }
        )
        NavigationBarItem(
            modifier = Modifier.testTag("nav_treasury"),
            selected = activeSection == Section.TREASURY,
            onClick = { onSelected(Section.TREASURY) },
            label = { Text(Section.TREASURY.title, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            icon = { Icon(Icons.Default.Lock, contentDescription = null) }
        )
        NavigationBarItem(
            modifier = Modifier.testTag("nav_alerts"),
            selected = activeSection == Section.ALERTS,
            onClick = { onSelected(Section.ALERTS) },
            label = { Text(Section.ALERTS.title, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            icon = {
                BadgedBox(
                    badge = {
                        if (alertsCount > 0) {
                            Badge(
                                containerColor = CrimsonRed,
                                contentColor = Color.White
                            ) {
                                Text("$alertsCount")
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                }
            }
        )
    }
}

// ----------------------------------------------------------------
// SECTION 1: PROFIT SCREEN (شاشة الأرباح)
// ----------------------------------------------------------------

@Composable
fun ProfitScreen(
    products: List<Product>,
    onAddUpdate: (Int, String, Double, Double, Double, String) -> Unit,
    onDelete: (Product) -> Unit,
    viewModel: AppViewModel
) {
    var editId by remember { mutableStateOf(0) }
    var prodName by remember { mutableStateOf("") }
    var buyPriceStr by remember { mutableStateOf("") }
    var addExpensesStr by remember { mutableStateOf("") }
    var sellPriceStr by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf(viewModel.getCurrentDateString()) }

    // Parse values for calculations
    val buyPrice = buyPriceStr.toDoubleOrNull() ?: 0.0
    val addExpenses = addExpensesStr.toDoubleOrNull() ?: 0.0
    val sellPrice = sellPriceStr.toDoubleOrNull() ?: 0.0

    val totalCost = buyPrice + addExpenses
    val expectedProfit = sellPrice - totalCost
    val marginPercentage = if (sellPrice > 0) (expectedProfit / sellPrice) * 100.0 else 0.0

    // Top Stats Calculation
    val totalSalesSum = products.sumOf { it.sellingPrice }
    val totalCostsSum = products.sumOf { it.purchasePrice + it.additionalExpenses }
    val totalNetProfit = totalSalesSum - totalCostsSum

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Stats Display
        Card(
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = GeoDarkNavy)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        // Drawing glowing blue sphere for depth
                        drawCircle(
                            color = Color(0x1B3B82F6),
                            radius = 200f,
                            center = androidx.compose.ui.geometry.Offset(100f, 100f)
                        )
                    }
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الإحصائيات العامة للمنتجات",
                        color = GeoBlueBadge,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x2210B981))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+12% الشهر الحالي",
                            color = Color(0xFF34D399),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text("إجمالي المبيعات", color = GeoBlueBadge.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("${moneyFormat.format(totalSalesSum)} ج.م", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text("إجمالي التكاليف", color = GeoBlueBadge.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("${moneyFormat.format(totalCostsSum)} ج.م", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text("صافي الأرباح", color = GoldAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("${moneyFormat.format(totalNetProfit)} ج.م", color = GoldAccent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    }
                }
            }
        }

        // Form Title
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GeoBluePrimary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (editId == 0) "إضافة عملية بيع ونشاط جديد" else "تعديل العملية المحددة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = GeoTextDark
            )
        }

        // Fields Block
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, CharcoalLight),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                OutlinedTextField(
                    value = prodName,
                    onValueChange = { prodName = it },
                    label = { Text("اسم الجهاز / المنتج") },
                    leadingIcon = { Icon(Icons.Default.ShoppingCart, null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_product_name"),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = buyPriceStr,
                        onValueChange = { buyPriceStr = it },
                        label = { Text("سعر الشراء") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_purchase_price"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = addExpensesStr,
                        onValueChange = { addExpensesStr = it },
                        label = { Text("المصروفات الإضافية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_extra_expense"),
                        singleLine = true
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = sellPriceStr,
                        onValueChange = { sellPriceStr = it },
                        label = { Text("سعر البيع") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_selling_price"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = dateStr,
                        onValueChange = { dateStr = it },
                        label = { Text("التاريخ (YYYY-MM-DD)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_product_date"),
                        singleLine = true
                    )
                }

                // Unexpected Live preview box
                if (buyPriceStr.isNotEmpty() || sellPriceStr.isNotEmpty() || addExpensesStr.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (expectedProfit >= 0) ForestLight else CrimsonLight)
                            .border(1.dp, if (expectedProfit >= 0) ForestGreen else CrimsonRed, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = if (expectedProfit >= 0) ForestGreen else CrimsonRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "المعاينة الفورية للأرباح المتوقعة:",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (expectedProfit >= 0) ForestGreen else CrimsonRed
                                    )
                                }
                                Text(
                                    text = "هامش الربح: ${String.format(Locale.US, "%.1f", marginPercentage)}%",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (expectedProfit >= 0) ForestGreen else CrimsonRed
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "إجمالي التكاليف: ${moneyFormat.format(totalCost)} ج.م | صافي الربح المتوقع: ${moneyFormat.format(expectedProfit)} ج.م",
                                fontSize = 12.sp,
                                color = CharcoalDark,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (prodName.isBlank() || buyPriceStr.isBlank() || sellPriceStr.isBlank()) {
                            return@Button
                        }
                        onAddUpdate(
                            editId,
                            prodName,
                            buyPrice,
                            addExpenses,
                            sellPrice,
                            dateStr.trim()
                        )
                        // Clear Inputs
                        editId = 0
                        prodName = ""
                        buyPriceStr = ""
                        addExpensesStr = ""
                        sellPriceStr = ""
                        dateStr = viewModel.getCurrentDateString()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("submit_product_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = if (editId == 0) Icons.Default.Add else Icons.Default.Check,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (editId == 0) "إضافة العملية وحفظها" else "💾 حفظ التعديل")
                }
                if (editId != 0) {
                    TextButton(
                        onClick = {
                            editId = 0
                            prodName = ""
                            buyPriceStr = ""
                            addExpensesStr = ""
                            sellPriceStr = ""
                            dateStr = viewModel.getCurrentDateString()
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("إلغاء التعديل", color = CrimsonRed)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GeoBluePrimary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "العمليات المسجلة مؤخراً (${products.size})",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = GeoTextDark
            )
        }

        // Products List
        if (products.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Info, null, tint = CharcoalGray, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("لا توجد منتجات مضافة حتى الآن. ابدأ بكتابة وحفظ منتج جديد.", color = CharcoalGray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(products, key = { it.id }) { item ->
                    val singleCost = item.purchasePrice + item.additionalExpenses
                    val singleProfit = item.sellingPrice - singleCost
                    val singleMargin = if (item.sellingPrice > 0) (singleProfit / item.sellingPrice) * 100 else 0.0

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, CharcoalLight),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(EmeraldLight),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.ShoppingCart, null, tint = EmeraldDark, modifier = Modifier.size(14.dp))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = item.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CharcoalDark)
                                }
                                Text(text = item.dateString, fontSize = 11.sp, color = CharcoalGray)
                            }
                            Divider(modifier = Modifier.padding(vertical = 8.dp), color = CharcoalLight)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("الشراء: ${moneyFormat.format(item.purchasePrice)} ج.م", fontSize = 12.sp)
                                Text("مصاريف: ${moneyFormat.format(item.additionalExpenses)} ج.م", fontSize = 12.sp)
                                Text("البيع: ${moneyFormat.format(item.sellingPrice)} ج.م", fontSize = 12.sp, color = EmeraldDark, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("صافي الربح: ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${moneyFormat.format(singleProfit)} ج.م",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (singleProfit >= 0) ForestGreen else CrimsonRed
                                    )
                                    Text(
                                        text = " (${String.format(Locale.US, "%.1f", singleMargin)}%)",
                                        fontSize = 11.sp,
                                        color = if (singleProfit >= 0) ForestGreen else CrimsonRed
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            editId = item.id
                                            prodName = item.name
                                            buyPriceStr = item.purchasePrice.toString()
                                            addExpensesStr = item.additionalExpenses.toString()
                                            sellPriceStr = item.sellingPrice.toString()
                                            dateStr = item.dateString
                                        },
                                        modifier = Modifier.size(32.dp).testTag("edit_product_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = EmeraldMedium, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onDelete(item) },
                                        modifier = Modifier.size(32.dp).testTag("delete_product_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------
// SECTION 2: MERCHANTS SCREEN (شاشة التجار)
// ----------------------------------------------------------------

@Composable
fun MerchantsScreen(
    merchants: List<Merchant>,
    onAdd: (String, String, Int, String) -> Unit,
    onDelete: (Merchant) -> Unit,
    merchantTxs: List<MerchantTransaction>,
    onAddTx: (Int, String, String, Double, String, String) -> Unit,
    onDeleteTx: (MerchantTransaction) -> Unit,
    viewModel: AppViewModel
) {
    var merchName by remember { mutableStateOf("") }
    var merchPhone by remember { mutableStateOf("") }
    var gracePeriodDaysStr by remember { mutableStateOf("30") }
    var showContactsSimDialog by remember { mutableStateOf(false) }
    var activeDetailsMerchant by remember { mutableStateOf<Merchant?>(null) }

    // Simulated contacts for quick testing in emulator Environment
    val simulatedContacts = listOf(
        Pair("الشركة الهندسية للهواتف والأجهزة", "01099887766"),
        Pair("مورد الجملة الرئيسي للمستوردين", "01233445566"),
        Pair("مكتب الشافعي للإلكترونيات والمحمول", "01522334455"),
        Pair("موزع الصيانة وقطع الغيار المعتمد", "01144556677")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, CharcoalLight),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "تسجيل تاجر / مورد جديد",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = merchName,
                    onValueChange = { merchName = it },
                    label = { Text("اسم التاجر / المورد") },
                    leadingIcon = { Icon(Icons.Default.Person, null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_merchant_name"),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = merchPhone,
                        onValueChange = { merchPhone = it },
                        label = { Text("رقم واتساب التاجر") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        leadingIcon = { Icon(Icons.Default.Phone, null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_merchant_phone"),
                        singleLine = true
                    )

                    Button(
                        onClick = { showContactsSimDialog = true },
                        modifier = Modifier
                            .height(56.dp)
                            .padding(top = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = CharcoalDark)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("جلب عينة جهات الاتصال", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = gracePeriodDaysStr,
                    onValueChange = { gracePeriodDaysStr = it },
                    label = { Text("مهلة السداد بالدَين (أيام)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_merchant_grace"),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (merchName.isBlank() || merchPhone.isBlank()) return@Button
                        val grace = gracePeriodDaysStr.toIntOrNull() ?: 30
                        onAdd(merchName, merchPhone, grace, viewModel.getCurrentDateString())
                        merchName = ""
                        merchPhone = ""
                        gracePeriodDaysStr = "30"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("submit_merchant_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حفظ بيانات التاجر")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "قائمة التجار والذمم المالية (${merchants.size})",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = CharcoalDark
        )

        if (merchants.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Person, null, tint = CharcoalGray, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("لا يوجد تجار مسجلين. سجل تاجر لتنظيم عمليات الآجل والدفعات المتبادلة.", color = CharcoalGray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(merchants, key = { it.id }) { item ->
                    val balanceValue = viewModel.getMerchantBalance(item.id, merchantTxs)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeDetailsMerchant = item },
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, CharcoalLight),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, null, tint = EmeraldMedium, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = item.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CharcoalDark)
                                }
                                Text("مهلة السداد: ${item.gracePeriodDays} يوم", fontSize = 11.sp, color = CharcoalGray, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("رقم واتساب: ${item.phone}", fontSize = 12.sp, color = CharcoalGray)

                            Divider(modifier = Modifier.padding(vertical = 8.dp), color = CharcoalLight)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("الحساب المتبقي: ", fontSize = 12.sp, color = CharcoalGray)
                                    val balanceFormatted = moneyFormat.format(kotlin.math.abs(balanceValue))
                                    if (balanceValue > 0) {
                                        // Red (We owe merchant)
                                        Text(
                                            text = "$balanceFormatted ج.م مستحق للتاجر",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CrimsonRed
                                        )
                                    } else {
                                        // Green (Prepaid or zero debt)
                                        Text(
                                            text = if (balanceValue == 0.0) "0.00 ج.م مستقر" else "$balanceFormatted- ج.م زيادة سداد",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ForestGreen
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("عرض كشف الحساب", fontSize = 11.sp, color = EmeraldMedium, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Default.KeyboardArrowLeft, null, tint = EmeraldMedium, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // SIMULATED SYSTEM CONTACTS DIALOG
    if (showContactsSimDialog) {
        Dialog(onDismissRequest = { showContactsSimDialog = false }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "محاكاة جلب جهات الاتصال",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "اختر أحد جهات الاتصال التالية التي يحاكيها النظام بهاتفك لسهولة الحركة ومجابهة فراغ المحاكي:",
                        style = MaterialTheme.typography.bodySmall,
                        color = CharcoalGray
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    simulatedContacts.forEach { contact ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    merchName = contact.first
                                    merchPhone = contact.second
                                    showContactsSimDialog = false
                                },
                            colors = CardDefaults.cardColors(containerColor = CharcoalLight),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Person, null, tint = CharcoalGray, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(contact.first, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(contact.second, fontSize = 11.sp, color = CharcoalGray)
                                }
                                Text("اختيار", fontSize = 11.sp, color = EmeraldMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { showContactsSimDialog = false },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("إلغاء", color = CrimsonRed)
                    }
                }
            }
        }
    }

    // MERCHANT DETAILS & STATEMENT SUB-PAGE DIALOG
    if (activeDetailsMerchant != null) {
        val merchant = activeDetailsMerchant!!
        val context = LocalContext.current
        val txsForMerch = merchantTxs.filter { it.merchantId == merchant.id }
        val finalBalanceVal = viewModel.getMerchantBalance(merchant.id, merchantTxs)

        var recordType by remember { mutableStateOf("DEBT") } // "DEBT" vs "PAYMENT"
        var recordAmtStr by remember { mutableStateOf("") }
        var recordDate by remember { mutableStateOf(viewModel.getCurrentDateString()) }
        var recordNotes by remember { mutableStateOf("") }

        Dialog(onDismissRequest = { activeDetailsMerchant = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CharcoalLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(merchant.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
                            Text("واتساب: ${merchant.phone}", fontSize = 11.sp, color = CharcoalGray)
                        }
                        IconButton(onClick = { activeDetailsMerchant = null }) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق")
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 6.dp))

                    // Remaining Score Highlight
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (finalBalanceVal > 0) CrimsonLight else ForestLight)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الحساب المتبقي المشترك:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${moneyFormat.format(kotlin.math.abs(finalBalanceVal))} ج.م" +
                                        (if (finalBalanceVal > 0) " (مستحق عليك)" else " (زيادة سداد/مستقر)"),
                                fontWeight = FontWeight.Bold,
                                color = if (finalBalanceVal > 0) CrimsonRed else ForestGreen,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // NEW TRANSACTION SECTION
                    Text("تسجيل حركة مالية جديدة", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalLight),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { recordType = "DEBT" }
                                ) {
                                    RadioButton(selected = recordType == "DEBT", onClick = { recordType = "DEBT" })
                                    Text("سحب بضاعة (دين)", fontSize = 11.sp)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { recordType = "PAYMENT" }
                                ) {
                                    RadioButton(selected = recordType == "PAYMENT", onClick = { recordType = "PAYMENT" })
                                    Text("سداد نقدي", fontSize = 11.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = recordAmtStr,
                                    onValueChange = { recordAmtStr = it },
                                    label = { Text("المبلغ", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_tx_amount"),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = recordDate,
                                    onValueChange = { recordDate = it },
                                    label = { Text("التاريخ", fontSize = 11.sp) },
                                    modifier = Modifier.weight(1.2f),
                                    singleLine = true
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = recordNotes,
                                onValueChange = { recordNotes = it },
                                label = { Text("ملاحظات البضاعة / الحركة") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    val amt = recordAmtStr.toDoubleOrNull() ?: return@Button
                                    onAddTx(merchant.id, merchant.name, recordType, amt, recordDate, recordNotes)
                                    recordAmtStr = ""
                                    recordNotes = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("إثبات وحفظ الحركة")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // ACTIONS ROW (WA Messaging)
                    Button(
                        onClick = {
                            val waMsg = if (finalBalanceVal > 0) {
                                "السلام عليكم يا سيد ${merchant.name}. تذكير بالحساب المشترك المستحق المتبقي للتسوية: ${moneyFormat.format(finalBalanceVal)} ج.م. شاكرين لحسن تعاونكم."
                            } else {
                                "السلام عليكم يا سيد ${merchant.name}. الحساب المتبقي المشترك تحت تسويتكم مستقر تماماً. تحياتنا لمشروعنا المشترك."
                            }
                            openWhatsAppRemote(context, merchant.phone, waMsg)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen, contentColor = PureWhite),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مراسلة تذكيرية عبر واتساب")
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("سجل كشف الحساب (${txsForMerch.size} حركات وثائقية)", fontWeight = FontWeight.Bold, fontSize = 12.sp)

                    // TIMELINE
                    if (txsForMerch.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("لا توجد حركات مسجلة لهذا التاجر بعد.", color = CharcoalGray, fontSize = 12.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(txsForMerch, key = { it.id }) { tx ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = ValueContainerBg(tx.type)),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1.0f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(if (tx.type == "DEBT") CrimsonRed else ForestGreen)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (tx.type == "DEBT") "سحب بضاعة دين (+)" else "سداد نقدي (-)",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = if (tx.type == "DEBT") CrimsonRed else ForestGreen
                                                )
                                            }
                                            Text("التاريخ: ${tx.dateString}", fontSize = 11.sp, color = CharcoalGray)
                                            if (tx.notes.isNotBlank()) {
                                                Text("شرح: ${tx.notes}", fontSize = 11.sp, color = CharcoalDark)
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${moneyFormat.format(tx.amount)} ج.م",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (tx.type == "DEBT") CrimsonRed else ForestGreen
                                            )
                                            IconButton(onClick = { onDeleteTx(tx) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonRed, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            onDelete(merchant)
                            activeDetailsMerchant = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed, contentColor = PureWhite),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("حذف ملف التاجر بالكامل")
                    }
                }
            }
        }
    }
}

@Composable
fun ValueContainerBg(type: String): Color {
    return if (type == "DEBT") CrimsonLight else ForestLight
}

// ----------------------------------------------------------------
// SECTION 3: INSTALLMENTS SCREEN (شاشة الأقساط)
// ----------------------------------------------------------------

@Composable
fun InstallmentsScreen(
    plans: List<InstallmentPlan>,
    scheduleItems: List<InstallmentScheduleItem>,
    onAddPlan: (String, String, Double, Double, Int, Double, String) -> Unit,
    onDeletePlan: (InstallmentPlan) -> Unit,
    onCollect: (InstallmentScheduleItem, String, Double, String) -> Unit,
    viewModel: AppViewModel
) {
    var custName by remember { mutableStateOf("") }
    var custPhone by remember { mutableStateOf("") }
    var sellPriceStr by remember { mutableStateOf("") }
    var downPaymentStr by remember { mutableStateOf("") }
    var monthsStr by remember { mutableStateOf("") }
    var interestRateStr by remember { mutableStateOf("0") }
    var startDateStr by remember { mutableStateOf(viewModel.getCurrentDateString()) }

    var activePlanDetails by remember { mutableStateOf<InstallmentPlan?>(null) }

    // Calc Monthly Installment live preview
    val sellPrice = sellPriceStr.toDoubleOrNull() ?: 0.0
    val downPayment = downPaymentStr.toDoubleOrNull() ?: 0.0
    val months = monthsStr.toIntOrNull() ?: 0
    val interestRate = interestRateStr.toDoubleOrNull() ?: 0.0
    val liveInstallmentAmt = viewModel.calculateMonthlyInstallment(sellPrice, downPayment, months, interestRate)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, CharcoalLight),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(GeoBluePrimary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "حاسبة الأقساط وجدول الشهور",
                        fontWeight = FontWeight.Bold,
                        color = GeoTextDark,
                        fontSize = 15.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = custName,
                        onValueChange = { custName = it },
                        label = { Text("اسم العميل") },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("input_customer_name"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = custPhone,
                        onValueChange = { custPhone = it },
                        label = { Text("رقم واتساب") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_customer_phone"),
                        singleLine = true
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = sellPriceStr,
                        onValueChange = { sellPriceStr = it },
                        label = { Text("سعر البيع الاجمالي") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_install_sell_price"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = downPaymentStr,
                        onValueChange = { downPaymentStr = it },
                        label = { Text("المقدم المدفوع") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_install_down"),
                        singleLine = true
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = monthsStr,
                        onValueChange = { monthsStr = it },
                        label = { Text("عدد الشهور") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_install_months"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = interestRateStr,
                        onValueChange = { interestRateStr = it },
                        label = { Text("الفائدة (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_install_interest"),
                        singleLine = true
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = startDateStr,
                    onValueChange = { startDateStr = it },
                    label = { Text("تاريخ بداية الاقساط") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // LIVE PREVIEW OF CALCULATED NET MONTHLY QIST
                if (months > 0 && sellPrice > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(EmeraldLight)
                            .border(1.dp, EmeraldDark, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, null, tint = EmeraldDark, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "الحاسبة الذكية للأقساط:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = EmeraldDark
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "القسط الشهري الصافي هو: ${moneyFormat.format(liveInstallmentAmt)} ج.م شهرياً لمدة $months شهر.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CharcoalDark
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (custName.isBlank() || custPhone.isBlank() || sellPriceStr.isBlank() || monthsStr.isBlank()) return@Button
                        onAddPlan(custName, custPhone, sellPrice, downPayment, months, interestRate, startDateStr)
                        custName = ""
                        custPhone = ""
                        sellPriceStr = ""
                        downPaymentStr = ""
                        monthsStr = ""
                        interestRateStr = "0"
                        startDateStr = viewModel.getCurrentDateString()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("submit_installment_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حفظ وتوليد خطة الأقساط")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GeoBluePrimary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "خطط الأقساط النشطة ومعدل التحصيل (${plans.size})",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = GeoTextDark
            )
        }

        if (plans.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.DateRange, null, tint = CharcoalGray, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("لا توجد خطة أقساط جارية. ابدأ بالحساب وتحتوي العميل.", color = CharcoalGray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(plans, key = { it.id }) { item ->
                    val clientSchedule = scheduleItems.filter { it.installmentPlanId == item.id }
                    val totalCollectable = clientSchedule.sumOf { it.requiredAmount }
                    val totalCollected = clientSchedule.sumOf { it.paidAmount }
                    val progressVal = if (totalCollectable > 0) (totalCollected / totalCollectable) else 0.0
                    val percentText = "${(progressVal * 100).toInt()}%"

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activePlanDetails = item },
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, CharcoalLight),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, null, tint = EmeraldDark, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = item.clientName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CharcoalDark)
                                }
                                Text("الخصم: $percentText محصل", fontSize = 11.sp, color = ForestGreen, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("رقم العميل: ${item.clientPhone}", fontSize = 11.sp, color = CharcoalGray)

                            Spacer(modifier = Modifier.height(8.dp))

                            // Beautiful Blue Progress Bar matching Geometric Balance
                            LinearProgressIndicator(
                                progress = progressVal.toFloat(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = GeoBluePrimary,
                                trackColor = CharcoalLight
                            )

                            Divider(modifier = Modifier.padding(vertical = 8.dp), color = CharcoalLight)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("قيمة القسط: ${moneyFormat.format(item.monthlyPayment)} ج.م / شهر", fontSize = 11.sp, color = CharcoalDark)
                                    Text("المتبقي: ${moneyFormat.format(totalCollectable - totalCollected)} ج.م", fontSize = 11.sp, color = CharcoalGray)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("إثبات وتحصيل القسط", fontSize = 11.sp, color = EmeraldMedium, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Default.KeyboardArrowLeft, null, tint = EmeraldMedium, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ACTIVE PLAN DETAILS & CHECKLIST/ENTRY DIALOG
    if (activePlanDetails != null) {
        val plan = activePlanDetails!!
        val context = LocalContext.current
        val clientSchedule = scheduleItems.filter { it.installmentPlanId == plan.id }
        val totalCollectable = clientSchedule.sumOf { it.requiredAmount }
        val totalCollected = clientSchedule.sumOf { it.paidAmount }
        val progressVal = if (totalCollectable > 0) (totalCollected / totalCollectable) else 0.0

        // Recording collection Dialog internal states
        var showCollectDialogId by remember { mutableStateOf<InstallmentScheduleItem?>(null) }
        var inputCollectAmtStr by remember { mutableStateOf("") }
        var inputCollectDate by remember { mutableStateOf(viewModel.getCurrentDateString()) }

        Dialog(onDismissRequest = { activePlanDetails = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CharcoalLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(plan.clientName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
                            Text("محمول واتساب: ${plan.clientPhone}", fontSize = 11.sp, color = CharcoalGray)
                        }
                        IconButton(onClick = { activePlanDetails = null }) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق")
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "جدول الشهور والتحصيل للعميل (سعر البيع: ${moneyFormat.format(plan.sellingPrice)} ج.م | مقدم: ${moneyFormat.format(plan.downPayment)} ج.م)",
                        fontSize = 11.sp,
                        color = CharcoalGray
                    )

                    Divider(modifier = Modifier.padding(vertical = 8.dp))

                    // Progress Overview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "تحصيل: ${(progressVal * 100).toInt()}% | ${moneyFormat.format(totalCollected)} ج.م من أصل ${moneyFormat.format(totalCollectable)} ج.م",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = ForestGreen
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = progressVal.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                        color = ForestGreen,
                        trackColor = CharcoalLight
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Schedule Items list
                    Text("أشهر السداد المستحقة لقنوات التوزيع:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    if (clientSchedule.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("جارٍ توليد جدول المدفوعات والشهريات...", color = CharcoalGray)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(clientSchedule, key = { it.id }) { item ->
                                val statusBg = if (item.isPaidFully) ForestLight else if (item.paidAmount > 0) AmberLight else CharcoalLight
                                val borderClr = if (item.isPaidFully) ForestGreen else if (item.paidAmount > 0) AmberYellow else CharcoalGray

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = statusBg),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, borderClr),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = if (item.isPaidFully) Icons.Default.Check else Icons.Default.Info,
                                                    contentDescription = null,
                                                    tint = if (item.isPaidFully) ForestGreen else CharcoalGray,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "القسط رقم ${item.monthIndex}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }

                                            Text(
                                                text = if (item.isPaidFully) "مدفوع بالكامل" else if (item.paidAmount > 0) "مدفوع جزئياً" else "مستحق وغير مدفوع",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (item.isPaidFully) ForestGreen else if (item.paidAmount > 0) GoldDark else CharcoalGray
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("تاريخ الاستحقاق: ${item.dueDateString}", fontSize = 11.sp, color = CharcoalGray)
                                            Text("القيمة: ${moneyFormat.format(item.requiredAmount)} ج.م", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }

                                        if (item.paidAmount > 0) {
                                            Text(
                                                text = "المبلغ المدفوع: ${moneyFormat.format(item.paidAmount)} ج.م",
                                                fontSize = 11.sp,
                                                color = ForestGreen,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // WAT Reminder Button
                                            IconButton(
                                                onClick = {
                                                    val waText = "تذكير كريم من مشروعنا: قسطك لشهر ${item.monthIndex} مستحق بتاريخ ${item.dueDateString} بمبلغ قيمة ${moneyFormat.format(item.requiredAmount)} ج.م (المدفوع: ${moneyFormat.format(item.paidAmount)} ج.م). يرجى التكرم بالتحصيل ولكم جزيل التقدير."
                                                    openWhatsAppRemote(context, plan.clientPhone, waText)
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Phone, "تذكير واتساب", tint = EmeraldMedium, modifier = Modifier.size(18.dp))
                                            }

                                            Spacer(modifier = Modifier.width(6.dp))

                                            Button(
                                                onClick = {
                                                    showCollectDialogId = item
                                                    inputCollectAmtStr = if (item.paidAmount > 0) item.paidAmount.toString() else item.requiredAmount.toString()
                                                },
                                                shape = RoundedCornerShape(4.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldMedium),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text("تحصيل واثبات", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onDeletePlan(plan)
                            activePlanDetails = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("حذف خطة الأقساط بشكل كامل")
                    }
                }
            }
        }

        // NESTED COLLECTION FORM FOR SPECIFIED MONTH
        if (showCollectDialogId != null) {
            val sItem = showCollectDialogId!!
            Dialog(onDismissRequest = { showCollectDialogId = null }) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("إثبات دفع القسط رقم ${sItem.monthIndex}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("مستحق الدفع: ${moneyFormat.format(sItem.requiredAmount)} ج.م", fontSize = 12.sp, color = CharcoalGray)
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = inputCollectAmtStr,
                            onValueChange = { inputCollectAmtStr = it },
                            label = { Text("المبلغ المدفوع الفعلي") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("collect_amount_field")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = inputCollectDate,
                            onValueChange = { inputCollectDate = it },
                            label = { Text("تاريخ السداد") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = { showCollectDialogId = null }) {
                                Text("إلغاء", color = CrimsonRed)
                            }
                            Button(
                                onClick = {
                                    val actPaid = inputCollectAmtStr.toDoubleOrNull() ?: sItem.requiredAmount
                                    onCollect(sItem, plan.clientName, actPaid, inputCollectDate)
                                    showCollectDialogId = null
                                }
                            ) {
                                Text("إثبات التحصيل")
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------
// SECTION 4: TREASURY SCREEN (شاشة الخزينة)
// ----------------------------------------------------------------

@Composable
fun TreasuryScreen(
    openingBalance: Double,
    treasuryTxs: List<TreasuryTransaction>,
    netSafeBalance: Double,
    onSaveOpening: (Double) -> Unit,
    onAddManual: (String, Double, String, String) -> Unit,
    onDeleteManual: (TreasuryTransaction) -> Unit,
    viewModel: AppViewModel
) {
    var openingBalanceStr by remember { mutableStateOf(if (openingBalance > 0) openingBalance.toString() else "") }
    var showAddInflowOutflow by remember { mutableStateOf(false) }

    // Manual Inflow / Outflow States
    var mType by remember { mutableStateOf("INFLOW") } // "INFLOW", "OUTFLOW", "WITHDRAWAL"
    var mAmtStr by remember { mutableStateOf("") }
    var mDateStr by remember { mutableStateOf(viewModel.getCurrentDateString()) }
    var mNotes by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Safe Cash Balance Card
        Card(
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            colors = CardDefaults.cardColors(containerColor = GeoDarkNavy)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        // Top level glowing blue aesthetic
                        drawCircle(
                            color = Color(0x223B82F6),
                            radius = 250f,
                            center = androidx.compose.ui.geometry.Offset(-80f, -80f)
                        )
                    }
                    .padding(22.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "رصيد الخزينة الفعلي المتاح",
                            color = GeoBlueBadge.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x2210B981))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "+12% الشهر الحالي",
                                color = Color(0xFF34D399),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Text(
                            text = moneyFormat.format(netSafeBalance),
                            color = PureWhite,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ج.م",
                            color = GeoBlueBadge,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x1AFFFFFF))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "شامل رأس المال والأرباح والتحصيلات مطروحاً منه المصروفات",
                        color = GeoBlueBadge.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Opening Balance Setup Card
        Card(
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, CharcoalLight),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = openingBalanceStr,
                    onValueChange = { openingBalanceStr = it },
                    label = { Text("الرصيد الافتتاحي للخزنة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_opening_balance"),
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val obAmt = openingBalanceStr.toDoubleOrNull() ?: 0.0
                        onSaveOpening(obAmt)
                    },
                    modifier = Modifier.height(56.dp).padding(top = 4.dp).testTag("save_opening_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("حفظ", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "السجل المالي الموحد (${treasuryTxs.size})",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = CharcoalDark
            )

            Button(
                onClick = { showAddInflowOutflow = true },
                modifier = Modifier.testTag("add_treasury_action"),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Add, null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("تسجيل حركة يدوية", fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (treasuryTxs.isEmpty() && openingBalance <= 0.0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Lock, null, tint = CharcoalGray, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("الخزنة فارغة. ابدأ بوضع رصيد افتتاحي أو تفعيل الإيرادات والمصروفات.", color = CharcoalGray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                // If there's an opening balance, show it at the top as an item
                if (openingBalance > 0.0) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ForestLight),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("الرصيد الافتتاحي (بشكل ثابت)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = ForestGreen)
                                    Text("تأسيس رأس مال الصندوق الأساسي للمحل", fontSize = 11.sp, color = CharcoalGray)
                                }
                                Text("+${moneyFormat.format(openingBalance)} ج.م", fontWeight = FontWeight.Black, fontSize = 14.sp, color = ForestGreen)
                            }
                        }
                    }
                }

                items(treasuryTxs, key = { it.id }) { tx ->
                    val colorAccent = if (tx.type == "INFLOW") ForestGreen else if (tx.type == "OUTFLOW") CrimsonRed else GoldDark
                    val containerBg = if (tx.type == "INFLOW") ForestLight else if (tx.type == "OUTFLOW") CrimsonLight else AmberLight
                    val typePrefix = if (tx.type == "INFLOW") "+" else "-"

                    Card(
                        colors = CardDefaults.cardColors(containerColor = containerBg),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.0f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(colorAccent)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = translateCategory(tx.category, tx.type),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = colorAccent
                                    )
                                }
                                Text("التاريخ: ${tx.dateString}", fontSize = 11.sp, color = CharcoalGray)
                                Text(tx.notes, fontSize = 11.sp, color = CharcoalDark)
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$typePrefix${moneyFormat.format(tx.amount)} ج.م",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    color = colorAccent
                                )
                                if (tx.category == "MANUAL") {
                                    IconButton(onClick = { onDeleteManual(tx) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonRed, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // MANAGE INFLOWS/OUTFLOWS DIALOG
    if (showAddInflowOutflow) {
        Dialog(onDismissRequest = { showAddInflowOutflow = false }) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier.padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("تسجيل حركة خزنة يدوية", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(
                            onClick = { mType = "INFLOW" },
                            modifier = Modifier
                                .weight(1f)
                                .background(if (mType == "INFLOW") ForestLight else Color.Transparent)
                        ) {
                            Text("📥 إيراد", color = if (mType == "INFLOW") ForestGreen else CharcoalGray)
                        }
                        TextButton(
                            onClick = { mType = "OUTFLOW" },
                            modifier = Modifier
                                .weight(1f)
                                .background(if (mType == "OUTFLOW") CrimsonLight else Color.Transparent)
                        ) {
                            Text("📤 مصروف", color = if (mType == "OUTFLOW") CrimsonRed else CharcoalGray)
                        }
                        TextButton(
                            onClick = { mType = "WITHDRAWAL" },
                            modifier = Modifier
                                .weight(1f)
                                .background(if (mType == "WITHDRAWAL") AmberLight else Color.Transparent)
                        ) {
                            Text("💸 شخصي", color = if (mType == "WITHDRAWAL") GoldDark else CharcoalGray)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = mAmtStr,
                        onValueChange = { mAmtStr = it },
                        label = { Text("المبلغ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("manual_tx_amount_field"),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = mDateStr,
                        onValueChange = { mDateStr = it },
                        label = { Text("التاريخ") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = mNotes,
                        onValueChange = { mNotes = it },
                        label = { Text("البيان والسبب") },
                        modifier = Modifier.fillMaxWidth().testTag("manual_tx_notes_field"),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { showAddInflowOutflow = false }) {
                            Text("إلغاء", color = CrimsonRed)
                        }
                        Button(
                            onClick = {
                                val amtNum = mAmtStr.toDoubleOrNull() ?: return@Button
                                if (mNotes.isBlank()) return@Button
                                onAddManual(mType, amtNum, mDateStr, mNotes)
                                mAmtStr = ""
                                mNotes = ""
                                showAddInflowOutflow = false
                            }
                        ) {
                            Text("حفظ وإضافة")
                        }
                    }
                }
            }
        }
    }
}

fun translateCategory(category: String, type: String): String {
    return when (category) {
        "MANUAL" -> if (type == "INFLOW") "إيرادات خارجية (يدوي)" else if (type == "OUTFLOW") "مصروفات عامة (يدوي)" else "مسحوبات شخصية (يدوي)"
        "AUTO_PRODUCT_BUY" -> "توليد تلقائي: شراء أصل بضاعة (-)"
        "AUTO_PRODUCT_SELL" -> "توليد تلقائي: بيع صنف وإيداع (+)"
        "AUTO_MERCHANT_PAY" -> "سداد نقدي لتاجر (-)"
        "AUTO_INSTALLMENT_DOWN" -> "دفعة مقدمة قسط عميل (+)"
        "AUTO_INSTALLMENT_COLLECT" -> "تحصيل قسط شهري عميل (+)"
        else -> "أخرى"
    }
}

// ----------------------------------------------------------------
// SECTION 5: ALERTS SCREEN (شاشة التنبيهات)
// ----------------------------------------------------------------

@Composable
fun AlertsScreen(
    alerts: List<AppViewModel.AlertItem>,
    viewModel: AppViewModel
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Visual Header / virtual assistant title
        Card(
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, CharcoalLight),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(if (alerts.isEmpty()) ForestLight else CrimsonLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (alerts.isEmpty()) Icons.Default.Check else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (alerts.isEmpty()) ForestGreen else CrimsonRed,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = "مساعدك الاستثماري التلقائي",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = EmeraldDark
                    )
                    Text(
                        text = if (alerts.isEmpty()) "كل حسابات الموردين والأقساط مستقرة، لا توجد متأخرات!" else "يوجد لديك ${alerts.size} مستحقة الدفع حالياً بحاجة لمتابعتك الخاصة.",
                        fontSize = 11.sp,
                        color = CharcoalGray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "المتأخرات والمديونيات المستحقة",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = CharcoalDark
        )
        Spacer(modifier = Modifier.height(6.dp))

        if (alerts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Check, null, tint = ForestGreen, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("ممتاز! جميع العملاء مسددين بالكامل والتجار ملتزم بآجالهم.", color = CharcoalGray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(alerts) { alert ->
                    val borderClr = if (alert.isCritical) CrimsonRed else AmberYellow
                    val bgClr = if (alert.isCritical) CrimsonLight else AmberLight

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, borderClr),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(bgClr),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (alert.type == "INSTALLMENT") Icons.Default.DateRange else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = borderClr,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(alert.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CharcoalDark)
                                }

                                // Badges
                                Badge(
                                    containerColor = borderClr,
                                    contentColor = if (alert.isCritical) Color.White else CharcoalDark,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (alert.isCritical) "متأخر جداً (+14 يوماً)" else "متأخر أيام قليلة",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text("العملية: ${alert.label}", fontSize = 12.sp, color = CharcoalGray)
                            Text("تاريخ الاستحقاق المفترض: ${alert.dueDateString}", fontSize = 11.sp, color = CharcoalGray)
                            Text("التأخير الفعلي: ${alert.daysDelayed} يوم", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = borderClr)

                            Divider(modifier = Modifier.padding(vertical = 8.dp), color = CharcoalLight)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("المبلغ المتأخر: ", fontSize = 12.sp, color = CharcoalGray)
                                    Text(
                                        "${moneyFormat.format(alert.amount)} ج.م",
                                        fontWeight = FontWeight.Bold,
                                        color = borderClr,
                                        fontSize = 14.sp
                                    )
                                }

                                Button(
                                    onClick = {
                                        val waText = if (alert.type == "INSTALLMENT") {
                                            "للإحاطة الكريمة يا سيد ${alert.name}، تذكير بمستحقات القسط المتبقي بقيمة ${moneyFormat.format(alert.amount)} ج.م متأخرة منذ ${alert.daysDelayed} يوماً. شاكرين طيب تفاهمكم وعلو مسؤوليتكم."
                                        } else {
                                            "وعليكم السلام يا سيد ${alert.name}، للتنويه المشترك بخصوص رصيد حسابنا المتأخر بقيمة ${moneyFormat.format(alert.amount)} ج.م الملتزم بسدادها كآجل وتجاوزت مهلة السداد بـ ${alert.daysDelayed} يوماً. نأمل تنسيق أقرب فرصة للتكامل والتسوية."
                                        }
                                        openWhatsAppRemote(context, alert.phone, waText)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = borderClr),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp).testTag("action_remind_${alert.phone}")
                                ) {
                                    Icon(Icons.Default.Phone, null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("متابعة فورية", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
