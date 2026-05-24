package com.example.data

import kotlinx.coroutines.flow.Flow

class AppRepository(private val appDao: AppDao) {

    // Products
    val allProducts: Flow<List<Product>> = appDao.getAllProducts()

    suspend fun insertProduct(product: Product): Long = appDao.insertProduct(product)
    
    suspend fun updateProduct(product: Product) = appDao.updateProduct(product)
    
    suspend fun deleteProduct(product: Product) = appDao.deleteProduct(product)

    // Merchants
    val allMerchants: Flow<List<Merchant>> = appDao.getAllMerchants()

    suspend fun insertMerchant(merchant: Merchant): Long = appDao.insertMerchant(merchant)
    
    suspend fun deleteMerchant(merchant: Merchant) {
        appDao.deleteMerchant(merchant)
        // Also clean up merchant's transactions and any corresponding treasury items
        // Let's implement cascade clearing inside our viewmodel/repository flow or manually here
    }

    // MerchantTransactions
    val allMerchantTransactions: Flow<List<MerchantTransaction>> = appDao.getAllMerchantTransactions()

    fun getTransactionsForMerchant(merchantId: Int): Flow<List<MerchantTransaction>> =
        appDao.getTransactionsForMerchant(merchantId)

    suspend fun insertMerchantTransaction(transaction: MerchantTransaction): Long =
        appDao.insertMerchantTransaction(transaction)

    suspend fun deleteMerchantTransaction(transaction: MerchantTransaction) =
        appDao.deleteMerchantTransaction(transaction)

    // InstallmentPlans
    val allInstallmentPlans: Flow<List<InstallmentPlan>> = appDao.getAllInstallmentPlans()

    suspend fun insertInstallmentPlan(plan: InstallmentPlan): Long = appDao.insertInstallmentPlan(plan)
    
    suspend fun deleteInstallmentPlan(plan: InstallmentPlan) {
        appDao.deleteInstallmentPlan(plan)
        appDao.deleteScheduleItemsForPlan(plan.id)
    }

    // InstallmentScheduleItems
    val allInstallmentScheduleItems: Flow<List<InstallmentScheduleItem>> = appDao.getAllInstallmentScheduleItems()

    fun getScheduleForPlan(planId: Int): Flow<List<InstallmentScheduleItem>> =
        appDao.getScheduleForPlan(planId)

    suspend fun insertInstallmentScheduleItem(item: InstallmentScheduleItem) =
        appDao.insertInstallmentScheduleItem(item)

    suspend fun updateInstallmentScheduleItem(item: InstallmentScheduleItem) =
        appDao.updateInstallmentScheduleItem(item)

    // TreasuryTransactions
    val allTreasuryTransactions: Flow<List<TreasuryTransaction>> = appDao.getAllTreasuryTransactions()

    suspend fun insertTreasuryTransaction(transaction: TreasuryTransaction): Long =
        appDao.insertTreasuryTransaction(transaction)

    suspend fun deleteTreasuryTransaction(transaction: TreasuryTransaction) =
        appDao.deleteTreasuryTransaction(transaction)

    suspend fun deleteAutoTreasuryTransaction(category: String, refId: Int) =
        appDao.deleteAutoTreasuryTransaction(category, refId)

    // TreasuryConfig
    val treasuryConfig: Flow<TreasuryConfig?> = appDao.getTreasuryConfig()

    suspend fun insertTreasuryConfig(config: TreasuryConfig) =
        appDao.insertTreasuryConfig(config)
}
