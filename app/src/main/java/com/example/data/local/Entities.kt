package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncStatusValue {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "shops")
data class ShopEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val ownerName: String,
    val phone: String = "",
    val address: String = "",
    val category: String,
    val currencyCode: String = "BDT",
    val openingCashBalance: Double = 0.0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "products",
    indices = [Index("userId"), Index("shopId")]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val name: String,
    val sku: String = "",
    val barcode: String = "",
    val category: String,
    val unit: String = "Piece",
    val purchasePrice: Double,
    val sellingPrice: Double,
    val currentStock: Double,
    val minStockAlert: Double = 5.0,
    val description: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "customers",
    indices = [Index("userId"), Index("shopId")]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val openingBalance: Double = 0.0,
    val totalPurchase: Double = 0.0,
    val totalPaid: Double = 0.0,
    val currentDue: Double = 0.0,
    val lastTransactionMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "suppliers",
    indices = [Index("userId"), Index("shopId")]
)
data class SupplierEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val openingBalance: Double = 0.0,
    val totalPurchase: Double = 0.0,
    val totalPaid: Double = 0.0,
    val currentPayable: Double = 0.0,
    val lastTransactionMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "sales",
    indices = [Index("userId"), Index("shopId"), Index("customerId")]
)
data class SaleEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val transactionNumber: String,
    val customerId: String? = null,
    val customerName: String,
    val subtotal: Double,
    val discount: Double = 0.0,
    val additionalCharge: Double = 0.0,
    val totalAmount: Double,
    val totalCogs: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val paymentMethod: String,
    val paymentAccount: String,
    val status: String = "COMPLETED",
    val itemsSummary: String,
    val itemCount: Int,
    val note: String = "",
    val transactionDateMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "sale_items",
    indices = [Index("saleId"), Index("productId")]
)
data class SaleItemEntity(
    @PrimaryKey val id: String,
    val saleId: String,
    val userId: String,
    val productId: String,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitSellingPrice: Double,
    val unitPurchaseCost: Double,
    val lineTotal: Double
)

@Entity(
    tableName = "purchases",
    indices = [Index("userId"), Index("shopId"), Index("supplierId")]
)
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val transactionNumber: String,
    val supplierId: String? = null,
    val supplierName: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val paymentMethod: String,
    val paymentAccount: String,
    val status: String = "COMPLETED",
    val itemsSummary: String,
    val itemCount: Int,
    val note: String = "",
    val transactionDateMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "purchase_items",
    indices = [Index("purchaseId"), Index("productId")]
)
data class PurchaseItemEntity(
    @PrimaryKey val id: String,
    val purchaseId: String,
    val userId: String,
    val productId: String,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitCost: Double,
    val lineTotal: Double
)

@Entity(
    tableName = "expenses",
    indices = [Index("userId"), Index("shopId")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val transactionNumber: String,
    val category: String,
    val title: String,
    val amount: Double,
    val paymentAccount: String,
    val note: String = "",
    val transactionDateMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "payments",
    indices = [Index("userId"), Index("shopId"), Index("partyId")]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val transactionNumber: String,
    val partyType: String, // CUSTOMER or SUPPLIER
    val partyId: String,
    val partyName: String,
    val direction: String, // RECEIVE or PAY
    val amount: Double,
    val paymentAccount: String,
    val note: String = "",
    val transactionDateMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "stock_movements",
    indices = [Index("userId"), Index("productId")]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val productId: String,
    val productName: String,
    val movementType: String,
    val quantityDelta: Double,
    val unitCost: Double,
    val resultingStock: Double,
    val reason: String,
    val referenceId: String? = null,
    val createdAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "cash_transactions",
    indices = [Index("userId"), Index("shopId")]
)
data class CashTransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val shopId: String,
    val accountType: String, // CASH, BANK, MOBILE
    val direction: String, // IN, OUT
    val category: String,
    val amount: Double,
    val description: String,
    val referenceId: String? = null,
    val transactionDateMillis: Long,
    val createdAtMillis: Long,
    val syncStatus: String = SyncStatusValue.PENDING
)

@Entity(
    tableName = "sync_queue",
    indices = [Index("userId"), Index("status")]
)
data class SyncQueueEntity(
    @PrimaryKey val operationId: String,
    val userId: String,
    val entityType: String,
    val entityId: String,
    val action: String, // UPSERT or DELETE
    val status: String = SyncStatusValue.PENDING,
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)
