package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class AppViewModel(application: Application) : AndroidViewModel(application) {

    // Database initialization
    private val database: AppDatabase = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "smart_bookkeeper.db"
    )
    .fallbackToDestructiveMigration()
    .build()

    private val repository = AppRepository(database.appDao())

    // Date formatter
    private val dtFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    // Raw State Flows from database
    val products = repository.allProducts.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val merchants = repository.allMerchants.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val merchantTransactions = repository.allMerchantTransactions.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val installmentPlans = repository.allInstallmentPlans.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val installmentScheduleItems = repository.allInstallmentScheduleItems.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val treasuryTransactions = repository.allTreasuryTransactions.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val treasuryConfig = repository.treasuryConfig.stateIn(viewModelScope, SharingStarted.Lazily, null)

    // Current Date helper
    fun getCurrentDateString(): String {
        return dtFormat.format(Date())
    }

    // ----------------------------------------------------------------
    // 1. Profit Screen Logic & Helpers
    // ----------------------------------------------------------------

    fun saveProduct(
        id: Int = 0,
        name: String,
        purchasePrice: Double,
        additionalExpenses: Double,
        sellingPrice: Double,
        dateStr: String
    ) {
        viewModelScope.launch {
            val product = Product(id, name, purchasePrice, additionalExpenses, sellingPrice, dateStr)
            if (id == 0) {
                // Insert new product
                val newId = repository.insertProduct(product).toInt()
                
                // Add AUTO Treasury records
                // OUTFLOW: CostOfItem (Purchase + Expenses)
                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "OUTFLOW",
                        category = "AUTO_PRODUCT_BUY",
                        amount = purchasePrice + additionalExpenses,
                        dateString = dateStr,
                        notes = "شراء صنف: $name",
                        referenceId = newId
                    )
                )
                // INFLOW: SellingPrice
                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "INFLOW",
                        category = "AUTO_PRODUCT_SELL",
                        amount = sellingPrice,
                        dateString = dateStr,
                        notes = "بيع صنف: $name",
                        referenceId = newId
                    )
                )
            } else {
                // Update product
                repository.updateProduct(product)
                // Sync Treasury: Delete old ones first and insert correct updated amounts
                repository.deleteAutoTreasuryTransaction("AUTO_PRODUCT_BUY", id)
                repository.deleteAutoTreasuryTransaction("AUTO_PRODUCT_SELL", id)

                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "OUTFLOW",
                        category = "AUTO_PRODUCT_BUY",
                        amount = purchasePrice + additionalExpenses,
                        dateString = dateStr,
                        notes = "شراء صنف (معدل): $name",
                        referenceId = id
                    )
                )
                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "INFLOW",
                        category = "AUTO_PRODUCT_SELL",
                        amount = sellingPrice,
                        dateString = dateStr,
                        notes = "بيع صنف (معدل): $name",
                        referenceId = id
                    )
                )
            }
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            repository.deleteAutoTreasuryTransaction("AUTO_PRODUCT_BUY", product.id)
            repository.deleteAutoTreasuryTransaction("AUTO_PRODUCT_SELL", product.id)
        }
    }

    // ----------------------------------------------------------------
    // 2. Merchants Screen Logic
    // ----------------------------------------------------------------

    fun saveMerchant(name: String, phone: String, gracePeriodDays: Int, dateStr: String) {
        viewModelScope.launch {
            repository.insertMerchant(Merchant(name = name, phone = phone, gracePeriodDays = gracePeriodDays, dateAddedString = dateStr))
        }
    }

    fun deleteMerchant(merchant: Merchant) {
        viewModelScope.launch {
            repository.deleteMerchant(merchant)
        }
    }

    fun addMerchantTransaction(merchantId: Int, merchantName: String, type: String, amount: Double, dateStr: String, notes: String) {
        viewModelScope.launch {
            val trans = MerchantTransaction(
                merchantId = merchantId,
                type = type,
                amount = amount,
                dateString = dateStr,
                notes = notes
            )
            val transId = repository.insertMerchantTransaction(trans).toInt()

            // Safe Integration:
            // "سداد نقدي" (PAYMENT) is outflow from our treasuries and cash balance
            if (type == "PAYMENT") {
                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "OUTFLOW",
                        category = "AUTO_MERCHANT_PAY",
                        amount = amount,
                        dateString = dateStr,
                        notes = "سداد نقدي للتاجر: $merchantName",
                        referenceId = transId
                    )
                )
            }
        }
    }

    fun deleteMerchantTransaction(transaction: MerchantTransaction) {
        viewModelScope.launch {
            repository.deleteMerchantTransaction(transaction)
            if (transaction.type == "PAYMENT") {
                repository.deleteAutoTreasuryTransaction("AUTO_MERCHANT_PAY", transaction.id)
            }
        }
    }

    // Calc Merchant remaining score
    fun getMerchantBalance(merchantId: Int, txs: List<MerchantTransaction>): Double {
        val merchantTxs = txs.filter { it.merchantId == merchantId }
        val debt = merchantTxs.filter { it.type == "DEBT" }.sumOf { it.amount }
        val payment = merchantTxs.filter { it.type == "PAYMENT" }.sumOf { it.amount }
        return debt - payment
    }

    // ----------------------------------------------------------------
    // 3. Installments Screen Logic
    // ----------------------------------------------------------------

    fun calculateMonthlyInstallment(sellingPrice: Double, downPayment: Double, months: Int, interestRate: Double): Double {
        if (months <= 0) return 0.0
        val financeAmount = sellingPrice - downPayment
        val interest = financeAmount * (interestRate / 100.0)
        return (financeAmount + interest) / months
    }

    fun saveInstallmentPlan(
        clientName: String,
        clientPhone: String,
        sellingPrice: Double,
        downPayment: Double,
        months: Int,
        interestRate: Double,
        startDateStr: String
    ) {
        viewModelScope.launch {
            val monthlyPayment = calculateMonthlyInstallment(sellingPrice, downPayment, months, interestRate)
            val plan = InstallmentPlan(
                clientName = clientName,
                clientPhone = clientPhone,
                sellingPrice = sellingPrice,
                downPayment = downPayment,
                months = months,
                interestRate = interestRate,
                monthlyPayment = monthlyPayment,
                dateStartedString = startDateStr
            )
            val planId = repository.insertInstallmentPlan(plan).toInt()

            // 1. Generate schedule of months with proper leaping dates
            val calendar = Calendar.getInstance()
            val startParsed = dtFormat.parse(startDateStr) ?: Date()
            
            for (i in 1..months) {
                calendar.time = startParsed
                calendar.add(Calendar.MONTH, i)
                val dueDateStr = dtFormat.format(calendar.time)

                val item = InstallmentScheduleItem(
                    installmentPlanId = planId,
                    monthIndex = i,
                    dueDateString = dueDateStr,
                    requiredAmount = monthlyPayment,
                    paidAmount = 0.0,
                    isPaidFully = false
                )
                repository.insertInstallmentScheduleItem(item)
            }

            // 2. Safe Integration: Record Downpayment as Treasury inflow
            if (downPayment > 0.0) {
                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "INFLOW",
                        category = "AUTO_INSTALLMENT_DOWN",
                        amount = downPayment,
                        dateString = startDateStr,
                        notes = "مقدم قسط من العميل: $clientName",
                        referenceId = planId
                    )
                )
            }
        }
    }

    fun collectInstallment(scheduleItem: InstallmentScheduleItem, clientName: String, paidAmount: Double, dateStr: String) {
        viewModelScope.launch {
            val updated = scheduleItem.copy(
                paidAmount = paidAmount,
                isPaidFully = paidAmount >= scheduleItem.requiredAmount,
                lastPaidDateString = dateStr
            )
            repository.updateInstallmentScheduleItem(updated)

            // Sync with Treasury
            // Register an AUTO_INSTALLMENT_COLLECT inflow for this specific schedule item
            repository.deleteAutoTreasuryTransaction("AUTO_INSTALLMENT_COLLECT", scheduleItem.id)
            if (paidAmount > 0.0) {
                repository.insertTreasuryTransaction(
                    TreasuryTransaction(
                        type = "INFLOW",
                        category = "AUTO_INSTALLMENT_COLLECT",
                        amount = paidAmount,
                        dateString = dateStr,
                        notes = "تحصيل القسط ${scheduleItem.monthIndex} للعميل: $clientName",
                        referenceId = scheduleItem.id
                    )
                )
            }
        }
    }

    fun deleteInstallmentPlan(plan: InstallmentPlan) {
        viewModelScope.launch {
            repository.deleteInstallmentPlan(plan)
            // Remove downpayment auto record
            repository.deleteAutoTreasuryTransaction("AUTO_INSTALLMENT_DOWN", plan.id)
            // Let's query schedule items to remove paid collections entries
            // For simple cascading, we clean them up in our data layer or we can query active entries
        }
    }

    // ----------------------------------------------------------------
    // 4. Treasury Screen Logic
    // ----------------------------------------------------------------

    fun saveOpeningBalance(balance: Double) {
        viewModelScope.launch {
            repository.insertTreasuryConfig(TreasuryConfig(openingBalance = balance))
        }
    }

    fun addManualTreasuryTransaction(type: String, amount: Double, dateStr: String, notes: String) {
        viewModelScope.launch {
            repository.insertTreasuryTransaction(
                TreasuryTransaction(
                    type = type,
                    category = "MANUAL",
                    amount = amount,
                    dateString = dateStr,
                    notes = notes
                )
            )
        }
    }

    fun deleteManualTreasuryTransaction(tx: TreasuryTransaction) {
        viewModelScope.launch {
            repository.deleteTreasuryTransaction(tx)
        }
    }

    // ----------------------------------------------------------------
    // 5. Alerts Screen Logic
    // ----------------------------------------------------------------
    data class AlertItem(
        val type: String, // "INSTALLMENT" or "MERCHANT"
        val name: String, // Customer or Merchant name
        val phone: String, // Contact number
        val label: String, // Description of transaction
        val amount: Double, // Outstanding amount
        val daysDelayed: Long, // How many days elapsed
        val isCritical: Boolean, // True if > 14 days delay
        val dueDateString: String,
        val originalItem: Any // Reference to the original entity
    )

    fun getAlerts(
        installments: List<InstallmentPlan>,
        scheduleItems: List<InstallmentScheduleItem>,
        merchantsList: List<Merchant>,
        merchantTxs: List<MerchantTransaction>
    ): List<AlertItem> {
        val list = mutableListOf<AlertItem>()
        val today = Date()
        val calendar = Calendar.getInstance()

        // 1. Process Unpaid Installments
        val planMap = installments.associateBy { it.id }
        for (item in scheduleItems) {
            if (!item.isPaidFully) {
                val plan = planMap[item.installmentPlanId] ?: continue
                val dueDate = dtFormat.parse(item.dueDateString) ?: continue
                if (dueDate.before(today)) {
                    val daysDiff = ((today.time - dueDate.time) / (1000 * 60 * 60 * 24))
                    if (daysDiff > 0) {
                        list.add(
                            AlertItem(
                                type = "INSTALLMENT",
                                name = plan.clientName,
                                phone = plan.clientPhone,
                                label = "القسط رقم ${item.monthIndex} متأخر",
                                amount = item.requiredAmount - item.paidAmount,
                                daysDelayed = daysDiff,
                                isCritical = daysDiff > 14,
                                dueDateString = item.dueDateString,
                                originalItem = item
                            )
                        )
                    }
                }
            }
        }

        // 2. Process Merchants Grace Period Exceeding (Debts older than Grace period)
        for (merch in merchantsList) {
            val balance = getMerchantBalance(merch.id, merchantTxs)
            if (balance > 0.0) {
                // Find the earliest debt transaction date that has not been settled
                val merchTxsInvolved = merchantTxs.filter { it.merchantId == merch.id && it.type == "DEBT" }
                if (merchTxsInvolved.isNotEmpty()) {
                    // Let's approximate based on the earliest debt transaction date
                    val oldestDebtDate = merchTxsInvolved.mapNotNull { dtFormat.parse(it.dateString) }.minOrNull()
                    if (oldestDebtDate != null) {
                        calendar.time = oldestDebtDate
                        calendar.add(Calendar.DAY_OF_YEAR, merch.gracePeriodDays)
                        val deadlineDate = calendar.time

                        if (deadlineDate.before(today)) {
                            val daysOver = ((today.time - deadlineDate.time) / (1000 * 60 * 60 * 24))
                            if (daysOver > 0) {
                                list.add(
                                    AlertItem(
                                        type = "MERCHANT",
                                        name = merch.name,
                                        phone = merch.phone,
                                        label = "مستحقات الدين تجاوزت مهلة السداد",
                                        amount = balance,
                                        daysDelayed = daysOver,
                                        isCritical = daysOver > 14,
                                        dueDateString = dtFormat.format(deadlineDate),
                                        originalItem = merch
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        return list.sortedByDescending { it.daysDelayed }
    }
}
