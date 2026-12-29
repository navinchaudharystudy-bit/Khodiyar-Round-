package com.example.data.repository

/**
 * Single source of truth for global (shared) top-level Firestore collection names
 * used across all devices so officers and beat guards see live updates together.
 */
object ForestSharedCollections {
    const val USERS = "users"
    const val APP_CONFIG = "app_config"
    const val AI_SETTINGS = "ai_settings"

    const val STAFF = "staff"
    const val ATTENDANCE = "attendance"
    const val DIARY = "diary"
    const val DIGITAL_DIARY = "digital_diary"
    const val PATROLS = "patrols"
    const val PATROL_TRACKS = "patrol_tracks"
    const val SIGHTINGS = "sightings"
    const val WATERPOINTS = "waterpoints"
    const val WATER_INSPECTIONS = "water_inspections"
    const val NAKA_RECORDS = "naka_records"
    const val INCIDENTS = "incidents"
    const val SOS_ALERTS = "sos_alerts"
    const val TASKS = "tasks"
    const val DOCUMENTS = "documents"
    const val VAULT_FOLDERS = "vault_folders"
    const val MAP_FOLDERS = "map_folders"
    const val MAP_LAYERS = "map_layers"
    const val VAULT_CATEGORIES = "vault_categories"
    const val DOCUMENT_ASSETS = "document_assets"
    const val NOTIFICATIONS = "notifications"
    const val AUDIT_LOGS = "audit_logs"

    const val STAFF_GPS_LOCATIONS = "staff_gps_locations"
    const val STAFF_GPS_STATUS = "staff_gps_status"
    const val GPS_DAILY_REPORTS = "gps_daily_reports"
    const val GPS_TRACKING_CONFIG = "gps_tracking_config"
    const val HIERARCHY = "hierarchy"
    const val FOREST_TREE_NODES = "forest_tree_nodes"

    const val FLORA_PROFILES = "flora_profiles"
    const val FLORA_PHOTOS = "flora_photos"
    const val FLORA_OBSERVATIONS = "flora_observations"

    fun docPath(collection: String, docId: String): String = "$collection/$docId"
}
