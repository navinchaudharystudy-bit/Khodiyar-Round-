package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Official Gujarat Forest Department Hierarchy / Organogram node stored offline-first in Room
 * and synced in real-time with Firestore `hierarchy` collection.
 */
@Entity(
    tableName = "hierarchy_nodes",
    indices = [
        Index(value = ["level", "sortOrder"]),
        Index(value = ["reportsToId"])
    ]
)
data class HierarchyNodeEntity(
    @PrimaryKey val id: String,
    val ownerUid: String = "",
    val level: Int, // 1..7
    val levelTitle: String = "",
    val positionTitle: String,
    val officerName: String = "",
    val areaOrOffice: String = "",
    val officeAddress: String = "",
    val mobileNumber: String = "",
    val email: String = "",
    val reportsToId: String = "",
    val chargeStatus: String = "PERMANENT", // PERMANENT | INCHARGE | VACANT
    val beatFilterTag: String = "HIGHER", // HIGHER | ROUND | BEAT | SUPPORT
    val linkedEmployeeId: String = "",
    val sortOrder: Int = 0,
    val isDefaultSeed: Boolean = false,
    val syncStatus: String = "PENDING",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface HierarchyDao {
    @Query("SELECT * FROM hierarchy_nodes ORDER BY level ASC, sortOrder ASC, positionTitle ASC")
    fun observeAllNodes(): Flow<List<HierarchyNodeEntity>>

    @Query("SELECT COUNT(*) FROM hierarchy_nodes")
    suspend fun getNodeCount(): Int

    @Query("SELECT * FROM hierarchy_nodes ORDER BY level ASC, sortOrder ASC")
    suspend fun getAllNodesOnce(): List<HierarchyNodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNode(node: HierarchyNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNodes(nodes: List<HierarchyNodeEntity>)

    @Query("DELETE FROM hierarchy_nodes WHERE id = :id")
    suspend fun deleteNodeById(id: String)

    @Query("UPDATE hierarchy_nodes SET syncStatus = :status WHERE id = :id")
    suspend fun updateNodeSyncStatus(id: String, status: String)
}
