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
 * Bilingual offline-first node for the interactive zoomable Staff Tree (Family Tree Organogram).
 * Stores Gujarati & English fields strictly separately so the UI renders pure single-language mode.
 * Syncs live with Firestore `forest_tree_nodes`.
 */
@Entity(
    tableName = "forest_tree_nodes",
    indices = [
        Index(value = ["parentId"]),
        Index(value = ["level", "sortOrder"])
    ]
)
data class ForestTreeNodeEntity(
    @PrimaryKey val id: String,
    val ownerUid: String = "",
    val parentId: String = "",
    val level: Int, // 0..14 (0 = Minister, 3 = PCCF & HoFF, 11 = Forester, 12 = Beat Guard/Tracker/Shramyogi/Labour)
    val wing: String = "WILDLIFE", // APEX | WILDLIFE | NORMAL | EXTENSION | RESEARCH
    val cadreClass: String = "", // CLASS_1 | CLASS_2 | CLASS_3 | CLASS_4 | ""
    val titleGu: String,
    val titleEn: String,
    val nameGu: String = "",
    val nameEn: String = "",
    val officeGu: String = "",
    val officeEn: String = "",
    val addressGu: String = "",
    val addressEn: String = "",
    val buckleId: String = "",
    val mobileNumber: String = "",
    val email: String = "",
    val joinDate: String = "",
    val postingDate: String = "",
    val retirementDate: String = "",
    val chargeStatus: String = "PERMANENT", // PERMANENT | INCHARGE | VACANT
    val extraChargeNoteGu: String = "",
    val extraChargeNoteEn: String = "",
    val linkedEmployeeId: String = "",
    val sortOrder: Int = 0,
    val isDefaultSeed: Boolean = false,
    val syncStatus: String = "PENDING",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface ForestTreeDao {
    @Query("SELECT * FROM forest_tree_nodes ORDER BY level ASC, sortOrder ASC, id ASC")
    fun observeAllNodes(): Flow<List<ForestTreeNodeEntity>>

    @Query("SELECT COUNT(*) FROM forest_tree_nodes")
    suspend fun getNodeCount(): Int

    @Query("SELECT id FROM forest_tree_nodes")
    suspend fun getAllNodeIds(): List<String>

    @Query("SELECT * FROM forest_tree_nodes WHERE id = :id LIMIT 1")
    suspend fun getNodeById(id: String): ForestTreeNodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNode(node: ForestTreeNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNodes(nodes: List<ForestTreeNodeEntity>)

    @Query("DELETE FROM forest_tree_nodes WHERE id = :id")
    suspend fun deleteNodeById(id: String)

    @Query("UPDATE forest_tree_nodes SET syncStatus = :status WHERE id = :id")
    suspend fun updateNodeSyncStatus(id: String, status: String)
}
