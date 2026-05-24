package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// 1. Entity: Product (الأرباح)
@Entity(tableName = "products")
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val purchasePrice: Double,
    val additionalExpenses: Double,
    val sellingPrice: Double,
    val dateString: String
)

// 2. Entity: Merchant (التجار)
@Entity(tableName = "merchants")
data class Merchant(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val phone: String,
    val gracePeriodDays: Int,
    val dateAddedString: String
)

// 3. Entity: MerchantTransaction (حركات الموردين / التجار)
@Entity(tableName = "merchant_transactions")
data class MerchantTransaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val merchantId: Int,
    val type: String, // "DEBT" (سحب بضاعة دين) or "PAYMENT" (سداد نقدي)
    val amount: Double,
    val dateString: String,
    val notes: String
)

// 4. Entity: InstallmentPlan (خطط الأقساط للعملاء)
@Entity(tableName = "installment_plans")
data class InstallmentPlan(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val clientName: String,
    val clientPhone: String,
    val sellingPrice: Double,
    val downPayment: Double,
    val months: Int,
    val interestRate: Double,
    val monthlyPayment: Double,
    val dateStartedString: String
)

// 5. Entity: InstallmentScheduleItem (جدول الشهور لسداد الأقساط)
@Entity(tableName = "installment_schedule_items")
data class InstallmentScheduleItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val installmentPlanId: Int,
    val monthIndex: Int, // 1, 2, ..., N
    val dueDateString: String,
    val requiredAmount: Double,
    val paidAmount: Double,
    val isPaidFully: Boolean,
    val lastPaidDateString: String = ""
)

// 6. Entity: TreasuryTransaction (الخزينة)
@Entity(tableName = "treasury_transactions")
data class TreasuryTransaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String, // "INFLOW" (إيراد), "OUTFLOW" (مصروف), "WITHDRAWAL" (مسحوب شخصي)
    val category: String, // "MANUAL", "AUTO_PRODUCT_BUY", "AUTO_PRODUCT_SELL", "AUTO_MERCHANT_PAY", "AUTO_INSTALLMENT_DOWN", "AUTO_INSTALLMENT_COLLECT"
    val amount: Double,
    val dateString: String,
    val notes: String,
    val referenceId: Int? = null
)

// 7. Entity: TreasuryConfig (الرصيد الافتتاحي للخزينة)
@Entity(tableName = "treasury_config")
data class TreasuryConfig(
    @PrimaryKey val id: Int = 1,
    val openingBalance: Double
)

// ---------------------- DAOs ----------------------

@Dao
interface AppDao {
    // Products
    @Query("SELECT * FROM products ORDER BY id DESC")
    fun getAllProducts(): Flow<List<Product>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: Product): Long

    @Update
    suspend fun updateProduct(product: Product)

    @Delete
    suspend fun deleteProduct(product: Product)

    // Merchants
    @Query("SELECT * FROM merchants ORDER BY id DESC")
    fun getAllMerchants(): Flow<List<Merchant>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchant(merchant: Merchant): Long

    @Delete
    suspend fun deleteMerchant(merchant: Merchant)

    // MerchantTransactions
    @Query("SELECT * FROM merchant_transactions ORDER BY id DESC")
    fun getAllMerchantTransactions(): Flow<List<MerchantTransaction>>

    @Query("SELECT * FROM merchant_transactions WHERE merchantId = :merchantId ORDER BY id DESC")
    fun getTransactionsForMerchant(merchantId: Int): Flow<List<MerchantTransaction>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchantTransaction(transaction: MerchantTransaction): Long

    @Delete
    suspend fun deleteMerchantTransaction(transaction: MerchantTransaction)

    // InstallmentPlans
    @Query("SELECT * FROM installment_plans ORDER BY id DESC")
    fun getAllInstallmentPlans(): Flow<List<InstallmentPlan>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallmentPlan(plan: InstallmentPlan): Long

    @Delete
    suspend fun deleteInstallmentPlan(plan: InstallmentPlan)

    @Query("DELETE FROM installment_schedule_items WHERE installmentPlanId = :planId")
    suspend fun deleteScheduleItemsForPlan(planId: Int)

    // InstallmentScheduleItems
    @Query("SELECT * FROM installment_schedule_items ORDER BY monthIndex ASC")
    fun getAllInstallmentScheduleItems(): Flow<List<InstallmentScheduleItem>>

    @Query("SELECT * FROM installment_schedule_items WHERE installmentPlanId = :planId ORDER BY monthIndex ASC")
    fun getScheduleForPlan(planId: Int): Flow<List<InstallmentScheduleItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallmentScheduleItem(item: InstallmentScheduleItem)

    @Update
    suspend fun updateInstallmentScheduleItem(item: InstallmentScheduleItem)

    // TreasuryTransactions
    @Query("SELECT * FROM treasury_transactions ORDER BY id DESC")
    fun getAllTreasuryTransactions(): Flow<List<TreasuryTransaction>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTreasuryTransaction(transaction: TreasuryTransaction): Long

    @Delete
    suspend fun deleteTreasuryTransaction(transaction: TreasuryTransaction)

    @Query("DELETE FROM treasury_transactions WHERE category = :category AND referenceId = :refId")
    suspend fun deleteAutoTreasuryTransaction(category: String, refId: Int)

    // TreasuryConfig
    @Query("SELECT * FROM treasury_config WHERE id = 1")
    fun getTreasuryConfig(): Flow<TreasuryConfig?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTreasuryConfig(config: TreasuryConfig)
}

// ---------------------- Database Class ----------------------

@Database(
    entities = [
        Product::class,
        Merchant::class,
        MerchantTransaction::class,
        InstallmentPlan::class,
        InstallmentScheduleItem::class,
        TreasuryTransaction::class,
        TreasuryConfig::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
}
