package ch.mcfx.urs.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// All values are strings because the backend serializes every DB column as a
// string. Typed cleanup is planned together with the Phase 2 sync work.

@Serializable
data class VehicleDto(
    @SerialName("vehicle_id") val id: String,
    @SerialName("vehicle_fuel_id") val fuelId: String,
    @SerialName("fuel_name") val fuelName: String,
    @SerialName("vehicle_brand") val brand: String,
    @SerialName("vehicle_model") val model: String,
    @SerialName("vehicle_year") val year: String,
    @SerialName("vehicle_engine_code") val engineCode: String = "",
    @SerialName("vehicle_type") val vehicleType: String = "car",
    @SerialName("vehicle_color") val color: String = "",
    @SerialName("vehicle_vin") val vin: String = "",
    @SerialName("vehicle_registration_number") val registrationNumber: String = "",
    @SerialName("vehicle_type_approval_number") val typeApprovalNumber: String = "",
    @SerialName("vehicle_displacement_ccm") val displacementCcm: String = "",
    @SerialName("vehicle_power_kw") val powerKw: String = "",
    @SerialName("vehicle_power_ps") val powerPs: String = "",
    @SerialName("vehicle_weight_kg") val weightKg: String = "",
    @SerialName("vehicle_first_registration_date") val firstRegistrationDate: String = "",
    @SerialName("vehicle_last_mfk_date") val lastMfkDate: String = "",
    // "1"/"0", same string-typed-boolean convention as fill_is_full_tank —
    // a container (e.g. a jerry can) has no odometer/consumption meaning;
    // see mcfx-urs/urs-backend#9.
    @SerialName("is_container") val isContainer: String = "0",
)

// Used for both create (POST) and update (PUT) — the backend's Vehicle
// request DTO takes the same shape for both (see web.Vehicle in
// urs-backend), unlike Fill which has a separate FillUpdatePayload.
@Serializable
data class VehiclePayload(
    @SerialName("vehicle_fuel_id") val fuelId: String,
    @SerialName("vehicle_brand") val brand: String,
    @SerialName("vehicle_model") val model: String,
    @SerialName("vehicle_year") val year: String,
    @SerialName("vehicle_engine_code") val engineCode: String = "",
    @SerialName("vehicle_type") val vehicleType: String = "car",
    @SerialName("vehicle_color") val color: String = "",
    @SerialName("vehicle_vin") val vin: String = "",
    @SerialName("vehicle_registration_number") val registrationNumber: String = "",
    @SerialName("vehicle_type_approval_number") val typeApprovalNumber: String = "",
    @SerialName("vehicle_displacement_ccm") val displacementCcm: String = "",
    @SerialName("vehicle_power_kw") val powerKw: String = "",
    @SerialName("vehicle_power_ps") val powerPs: String = "",
    @SerialName("vehicle_weight_kg") val weightKg: String = "",
    @SerialName("vehicle_first_registration_date") val firstRegistrationDate: String = "",
    @SerialName("vehicle_last_mfk_date") val lastMfkDate: String = "",
    @SerialName("is_container") val isContainer: String = "0",
)

@Serializable
data class FillingStationDto(
    @SerialName("filling_station_id") val id: String,
    @SerialName("filling_station_name") val name: String,
    @SerialName("filling_station_counter") val counter: String,
    @SerialName("filling_station_address") val address: String,
    @SerialName("filling_station_latitude") val latitude: String,
    @SerialName("filling_station_longitude") val longitude: String,
)

@Serializable
data class FillDto(
    @SerialName("fill_id") val id: String,
    @SerialName("fill_date") val date: String,
    @SerialName("fill_vehicle_id") val vehicleId: String,
    @SerialName("fill_station_id") val stationId: String,
    // Non-empty only on a container-to-vehicle transfer fill — see
    // mcfx-urs/urs-backend#9/mcfx-urs/urs-android#87.
    @SerialName("fill_source_vehicle_id") val sourceVehicleId: String = "",
    @SerialName("fill_fuel_id") val fuelId: String,
    @SerialName("fill_price") val pricePerLiter: String,
    @SerialName("fill_amount") val liters: String,
    @SerialName("fill_odometer") val odometer: String,
    @SerialName("fill_is_full_tank") val isFullTank: String = "1",
    @SerialName("fill_currency_code") val currencyCode: String = "CHF",
    // Empty until the async FX-resolution job (backend-side) fills it in;
    // "" mirrors the backend's own nullable-column-as-empty-string convention.
    @SerialName("fill_amount_chf") val amountChf: String = "",
    @SerialName("fill_amount_chf_locked") val amountChfLocked: String = "0",
)

@Serializable
data class OdometerEntryDto(
    @SerialName("id") val id: String,
    @SerialName("date") val date: String,
    @SerialName("mileage") val mileage: String,
    @SerialName("vehicle_id") val vehicleId: String,
    @SerialName("driven") val driven: String,
)

@Serializable
data class FillingStationPayload(
    @SerialName("filling_station_name") val name: String,
    @SerialName("filling_station_address") val address: String = "",
    @SerialName("filling_station_latitude") val latitude: String = "",
    @SerialName("filling_station_longitude") val longitude: String = "",
)

// A computed geocoding result, not a DB-mirroring column — real Double,
// unlike this file's usual all-String convention (see the top-of-file
// comment).
@Serializable
data class GeocodeResultDto(
    @SerialName("latitude") val latitude: Double,
    @SerialName("longitude") val longitude: Double,
)

@Serializable
data class FillPayload(
    @SerialName("fill_date") val date: String,
    @SerialName("fill_vehicle_id") val vehicleId: String,
    // Null/empty signals "create an ad-hoc station instead" — matches the
    // backend's own `FillStationID == ""` check — in which case
    // [stationLatitude]/[stationLongitude] are required, unless
    // [sourceVehicleId] is set (a transfer needs neither).
    @SerialName("fill_station_id") val stationId: String? = null,
    // Set only on a container-to-vehicle transfer fill — the backend then
    // skips the station/GPS requirement and never auto-records a fuel
    // price from it (mcfx-urs/urs-backend#9).
    @SerialName("fill_source_vehicle_id") val sourceVehicleId: String? = null,
    @SerialName("fill_fuel_id") val fuelId: String,
    @SerialName("fill_price") val pricePerLiter: String,
    @SerialName("fill_amount") val liters: String,
    @SerialName("fill_odometer") val odometer: String,
    @SerialName("driven") val driven: String,
    @SerialName("filling_station_counter") val stationCounter: String,
    // Always sent explicitly rather than left to the backend's own default:
    // the backend echoes back whatever string was sent, not its resolved
    // default, so relying on omission here would desync local state from
    // what the create response actually reports.
    @SerialName("fill_currency_code") val currencyCode: String = "CHF",
    // Left at its default ("1", full) whenever the fill is a full tank —
    // the app's Json config omits fields at their default value
    // (encodeDefaults is unset), so "1" simply isn't sent, which the
    // backend already treats identically to an explicit "1" (its own
    // rollout-safety default). Only "0" (partial) is ever actually
    // serialized onto the wire.
    @SerialName("fill_is_full_tank") val isFullTank: String = "1",
    @SerialName("station_latitude") val stationLatitude: String? = null,
    @SerialName("station_longitude") val stationLongitude: String? = null,
)

// Separate from FillPayload (no driven/stationCounter/GPS fields) — mirrors
// ListItemUpdatePayload's split from ListItemPayload. The backend's
// `PUT /api/v1/fill/{id}` route ignores driven/filling_station_counter
// entirely and has no ad-hoc-station-creation branch, so fill_station_id is
// always a known station here.
@Serializable
data class FillUpdatePayload(
    @SerialName("fill_date") val date: String,
    @SerialName("fill_vehicle_id") val vehicleId: String,
    @SerialName("fill_station_id") val stationId: String,
    @SerialName("fill_source_vehicle_id") val sourceVehicleId: String? = null,
    @SerialName("fill_fuel_id") val fuelId: String,
    @SerialName("fill_price") val pricePerLiter: String,
    @SerialName("fill_amount") val liters: String,
    @SerialName("fill_odometer") val odometer: String,
    @SerialName("fill_currency_code") val currencyCode: String = "CHF",
    @SerialName("fill_is_full_tank") val isFullTank: String = "1",
)

@Serializable
data class FuelDto(
    @SerialName("fuel_id") val id: String,
    @SerialName("fuel_name") val name: String,
    // "" = not set — converts a container transfer's weighed amount
    // (before/after) into liters; see mcfx-urs/urs-backend#9. Read-only
    // client-side today, no edit path in this app.
    @SerialName("density_kg_per_liter") val densityKgPerLiter: String = "",
)

// Records a price observed at a known station, independent of a fill-up
// (e.g. seen while driving past without stopping). Rejected server-side for
// an unknown or ad-hoc (SOURCE_GPS_AUTO) station — same reusable-station
// requirement as the auto-record-on-fill-up path.
@Serializable
data class FuelPricePayload(
    val date: String,
    val price: String,
    @SerialName("fuel_type_id") val fuelTypeId: String,
    @SerialName("station_id") val stationId: String,
)

@Serializable
data class FuelPriceDto(
    val id: String,
    val date: String,
    val price: String,
    @SerialName("fuel_type_id") val fuelTypeId: String,
    @SerialName("station_id") val stationId: String,
)

@Serializable
data class CurrencyDto(
    @SerialName("currency_code") val code: String,
    @SerialName("currency_name") val name: String,
)

// catalog_product/catalog_category are the shared/public reference
// pool; inventory/list are independent, ownable, shareable containers built
// on top of it. Replaces the old InventoryCategoryDto/InventoryCategoryPayload
// (inventory_category is gone entirely) and the old InventoryProductDto/
// InventoryProductPayload shape (categoryId/name/recent-notes moved to or
// derived from catalog_product).

@Serializable
data class CatalogCategoryDto(
    @SerialName("catalog_category_id") val id: String,
    @SerialName("catalog_category_source") val source: String = "",
    @SerialName("catalog_category_source_category_id") val sourceCategoryId: String = "",
    @SerialName("catalog_category_name") val name: String,
    @SerialName("catalog_category_catalog_image_id") val catalogImageId: String = "",
)

@Serializable
data class NewCatalogCategoryPayload(
    @SerialName("catalog_category_name") val name: String,
)

@Serializable
data class NewCatalogCategoryResponseDto(
    @SerialName("catalog_category_id") val id: String,
    @SerialName("catalog_category_name") val name: String,
)

// Rename/re-link a manually-created category (source='manual' only,
// enforced server-side) — "" clears the image link, same nullable-as-empty
// convention as the rest of this file.
@Serializable
data class CatalogCategoryUpdatePayload(
    @SerialName("catalog_category_name") val name: String,
    @SerialName("catalog_category_catalog_image_id") val catalogImageId: String = "",
)

// Empty string = not set, mirrors the backend's COALESCE(..., '') for these
// columns.
@Serializable
data class CatalogProductDto(
    @SerialName("catalog_product_id") val id: String,
    @SerialName("catalog_product_source") val source: String = "",
    @SerialName("catalog_product_source_product_id") val sourceProductId: String = "",
    @SerialName("catalog_product_category_name") val categoryName: String,
    @SerialName("catalog_product_catalog_category_id") val catalogCategoryId: String = "",
    @SerialName("catalog_product_name") val name: String,
    @SerialName("catalog_product_search_terms") val searchTerms: String = "",
    @SerialName("catalog_product_brands") val brands: String = "",
    @SerialName("catalog_product_popularity_index") val popularityIndex: String = "",
    @SerialName("catalog_product_catalog_image_id") val catalogImageId: String = "",
    // Most-recently-used notes for this product's list items, newest first
    // (1 = most recent) — global per catalog product, moved off the
    // old per-household inventory_product, shifted 1→2→3 server-side each
    // time a distinct note is used again. Surfaced as tap-to-fill chips in
    // AddProductScreen's note step.
    @SerialName("catalog_product_recent_note_1") val recentNote1: String = "",
    @SerialName("catalog_product_recent_note_2") val recentNote2: String = "",
    @SerialName("catalog_product_recent_note_3") val recentNote3: String = "",
    @SerialName("catalog_product_barcodes") val barcodes: List<String> = emptyList(),
    // Clone fields: "" = a standalone product. Name, category, search terms
    // and image above are already resolved through the template.
    @SerialName("catalog_product_template_id") val templateId: String = "",
    @SerialName("catalog_product_size_amount") val sizeAmount: String = "",
    @SerialName("catalog_product_size_unit") val sizeUnit: String = "",
)

@Serializable
data class NewCatalogProductPayload(
    @SerialName("catalog_product_name") val name: String,
    // "" = uncategorized, same nullable-column-as-empty-string convention as CatalogProductDto.
    @SerialName("catalog_product_catalog_category_id") val catalogCategoryId: String = "",
    // true rejects with 409 instead of silently reusing an existing row
    // (any source) with the same name — Product Management's "New
    // product" form sets this; the shopping-list/inventory quick-add flow
    // leaves it false to keep its intentional find-or-create dedup
    // behavior (see urs-backend's CreateCatalogProductStrict).
    @SerialName("require_new") val requireNew: Boolean = false,
    // Set on the barcode-scan create-new-product path — stored only on the
    // freshly created row (see urs-backend's GetOrCreateCatalogProduct).
    @SerialName("catalog_product_barcode") val barcode: String = "",
    // Set to create (or find) a clone of that template with this brand and
    // size; name and category are then ignored by the backend.
    @SerialName("catalog_product_template_id") val templateId: String = "",
    @SerialName("catalog_product_brands") val brands: String = "",
    @SerialName("catalog_product_size_amount") val sizeAmount: String = "",
    @SerialName("catalog_product_size_unit") val sizeUnit: String = "",
    @SerialName("catalog_product_catalog_image_id") val catalogImageId: String = "",
)

@Serializable
data class BarcodeRequestPayload(
    @SerialName("catalog_product_barcode") val barcode: String,
)

// 404 body of the barcode lookup: the suggestion comes from Open Food Facts
// via the backend, null when there is none.
@Serializable
data class BarcodeLookupMissDto(
    val suggestion: BarcodeSuggestionDto? = null,
)

@Serializable
data class BarcodeSuggestionDto(
    val name: String = "",
    val brand: String = "",
    // As received from Open Food Facts, e.g. "1 l" or "250 g".
    val quantity: String = "",
)

// Rename/re-link a manually-created product (source='manual' only,
// enforced server-side) — "" clears a link, same nullable-as-empty
// convention as the rest of this file.
@Serializable
data class CatalogProductUpdatePayload(
    @SerialName("catalog_product_name") val name: String,
    @SerialName("catalog_product_catalog_category_id") val catalogCategoryId: String = "",
    @SerialName("catalog_product_catalog_image_id") val catalogImageId: String = "",
    @SerialName("catalog_product_barcode") val barcode: String = "",
    // Non-empty: the row becomes (or stays) a clone of this template with the
    // brand and size below; name and category are then ignored. Empty: a
    // standalone product, brand and size must be empty.
    @SerialName("catalog_product_template_id") val templateId: String = "",
    @SerialName("catalog_product_brands") val brands: String = "",
    @SerialName("catalog_product_size_amount") val sizeAmount: String = "",
    @SerialName("catalog_product_size_unit") val sizeUnit: String = "",
)

// One entry from the reusable-image picker (GET /api/v1/catalog-image) —
// also reused for the admin pending-review list and the response of
// generateCatalogImage, which only ever fill a subset of these
// fields; the rest fall back to their defaults.
@Serializable
data class CatalogImageDto(
    @SerialName("catalog_image_id") val id: String,
    @SerialName("catalog_image_source_image_name") val sourceImageName: String = "",
    @SerialName("catalog_image_extension") val extension: String = "",
    // "approved" or "pending_review" — always "approved" for rows
    // from the reuse picker, meaningful for the admin pending list.
    @SerialName("catalog_image_status") val status: String = "",
    @SerialName("catalog_image_linked_names") val linkedNames: String = "",
)

// Request body for generateCatalogImage — description is the
// optional free-text field from the product form; the backend falls back
// to productName as the prompt subject when it's blank.
@Serializable
data class GenerateCatalogImagePayload(
    @SerialName("product_name") val productName: String,
    @SerialName("description") val description: String = "",
)

// 204 No Content (untracked anywhere the caller can access) maps to this
// simply not being decoded at all — see UrsApi.getQuantityOnHand's own
// Response<...> wrapping.
@Serializable
data class QuantityOnHandDto(
    @SerialName("quantity_on_hand") val quantity: String,
)

@Serializable
data class InventoryDto(
    @SerialName("inventory_id") val id: String,
    @SerialName("inventory_name") val name: String,
    @SerialName("inventory_owner_user_id") val ownerUserId: String = "",
)

@Serializable
data class InventoryPayload(
    @SerialName("inventory_name") val name: String,
)

@Serializable
data class InventoryCreateResponseDto(
    @SerialName("inventory_id") val id: String,
    @SerialName("inventory_name") val name: String,
)

@Serializable
data class InventoryShareDto(
    @SerialName("inventory_share_id") val id: String,
    @SerialName("inventory_share_inventory_id") val inventoryId: String,
    @SerialName("inventory_share_user_id") val userId: String,
)

@Serializable
data class InventorySharePayload(
    @SerialName("inventory_share_user_id") val userId: String,
)

@Serializable
data class InventoryProductDto(
    @SerialName("inventory_product_id") val id: String,
    @SerialName("inventory_product_inventory_id") val inventoryId: String,
    @SerialName("inventory_product_catalog_product_id") val catalogProductId: String,
    @SerialName("inventory_product_quantity") val quantity: String = "",
    @SerialName("inventory_product_first_threshold") val firstThreshold: String = "",
    @SerialName("inventory_product_second_threshold") val secondThreshold: String = "",
    @SerialName("inventory_product_reminder_threshold") val reminderThreshold: String = "",
    @SerialName("inventory_product_reminder_hour") val reminderHour: String = "",
    @SerialName("inventory_product_reminder_minute") val reminderMinute: String = "",
)

// The create route's response echoes only the fields the backend's own
// InventoryProduct request struct carries (id, inventoryId, catalogProductId,
// quantity — no threshold/reminder fields, those are only ever set via the
// dedicated settings route below) — kept as its own type rather than reusing
// InventoryProductDto so a missing threshold field here is never mistaken
// for "explicitly cleared".
@Serializable
data class InventoryProductCreateResponseDto(
    @SerialName("inventory_product_id") val id: String,
    @SerialName("inventory_product_inventory_id") val inventoryId: String,
    @SerialName("inventory_product_catalog_product_id") val catalogProductId: String,
    @SerialName("inventory_product_quantity") val quantity: String = "",
)

@Serializable
data class InventoryProductCreatePayload(
    @SerialName("inventory_product_inventory_id") val inventoryId: String,
    @SerialName("inventory_product_catalog_product_id") val catalogProductId: String,
    @SerialName("inventory_product_quantity") val quantity: String = "",
)

// PUT /inventory-product/{id} — quantity is the only field that can change
// post-creation — the catalog product link and inventory are both
// fixed at creation time, no more re-categorization.
@Serializable
data class InventoryProductQuantityPayload(
    @SerialName("inventory_product_quantity") val quantity: String,
    // Basis timestamp for the backend's last-write-wins guard: the update
    // lands only if the row wasn't changed since this moment, else 409.
    @SerialName("inventory_product_updated_at") val updatedAt: String = "",
)

// Separate from InventoryProductQuantityPayload so updating thresholds/
// reminder can never accidentally touch quantity — mirrors the backend's
// dedicated PUT /api/v1/inventory-product/{id}/settings route.
@Serializable
data class InventoryProductSettingsPayload(
    @SerialName("inventory_product_first_threshold") val firstThreshold: String,
    @SerialName("inventory_product_second_threshold") val secondThreshold: String,
    @SerialName("inventory_product_reminder_threshold") val reminderThreshold: String,
    @SerialName("inventory_product_reminder_hour") val reminderHour: String,
    @SerialName("inventory_product_reminder_minute") val reminderMinute: String,
)

@Serializable
data class ListDto(
    @SerialName("list_id") val id: String,
    @SerialName("list_name") val name: String,
    @SerialName("list_owner_user_id") val ownerUserId: String = "",
)

@Serializable
data class ListPayload(
    @SerialName("list_name") val name: String,
    // Only sent (and only read by the backend) on PUT: basis timestamp for
    // the last-write-wins guard. Null on create.
    @SerialName("list_updated_at") val updatedAt: String? = null,
)

@Serializable
data class ListShareDto(
    @SerialName("list_share_id") val id: String,
    @SerialName("list_share_list_id") val listId: String,
    @SerialName("list_share_user_id") val userId: String,
)

@Serializable
data class ListSharePayload(
    @SerialName("list_share_user_id") val userId: String,
)

// Covers both the plain create-response shape (list_item_id/list_item_list_id/
// list_item_catalog_product_id/list_item_note only — see web.ListItem in
// urs-backend) and the denormalized GET-list shape (adds the joined
// catalog_product/catalog_category names — see data.ListItem) with one type:
// the joined fields simply stay at their default on a create response.
// `list_item_checked` is gone entirely — adding/removing an item
// from a list is the only state transition now.
@Serializable
data class ListItemDto(
    @SerialName("list_item_id") val id: String,
    @SerialName("list_item_list_id") val listId: String,
    @SerialName("list_item_catalog_product_id") val catalogProductId: String,
    @SerialName("catalog_product_name") val productName: String = "",
    @SerialName("catalog_product_catalog_category_id") val categoryId: String = "",
    @SerialName("catalog_category_name") val categoryName: String = "",
    @SerialName("list_item_note") val note: String = "",
    @SerialName("list_item_quantity") val quantity: Int? = null,
    @SerialName("list_item_on_sale") val onSale: Boolean = false,
    // Store tag of the item (mcfx-urs/urs-backend#25); null = none.
    @SerialName("list_item_store") val store: TagDto? = null,
)

@Serializable
data class ListItemPayload(
    @SerialName("list_item_list_id") val listId: String,
    @SerialName("list_item_catalog_product_id") val catalogProductId: String,
    @SerialName("list_item_note") val note: String = "",
    @SerialName("list_item_quantity") val quantity: Int? = null,
    @SerialName("list_item_on_sale") val onSale: Boolean = false,
    // Store name, created if new; null is not sent (no store).
    @SerialName("list_item_store_name") val storeName: String? = null,
)

// Separate from ListItemPayload so an update can never accidentally touch
// listId/catalogProductId — mirrors InventoryProductSettingsPayload's split
// from InventoryProductQuantityPayload, and matches the backend's own PUT
// route, which reads list_item_note/list_item_quantity/list_item_on_sale
// from the body.
@Serializable
data class ListItemUpdatePayload(
    @SerialName("list_item_note") val note: String = "",
    @SerialName("list_item_quantity") val quantity: Int? = null,
    @SerialName("list_item_on_sale") val onSale: Boolean = false,
    // Store name, created if new; "" clears the store.
    @SerialName("list_item_store_name") val storeName: String? = null,
    // Basis timestamp for the backend's last-write-wins guard.
    @SerialName("list_item_updated_at") val updatedAt: String = "",
)

@Serializable
data class RecentlyUsedProductDto(
    @SerialName("catalog_product_id") val catalogProductId: String,
    @SerialName("last_used_at") val lastUsedAt: String,
)

@Serializable
data class WorkTimeBreakDto(
    @SerialName("work_time_break_id") val id: String = "",
    @SerialName("work_time_break_start_time") val startTime: String,
    @SerialName("work_time_break_end_time") val endTime: String,
)

@Serializable
data class WorkTimeEntryDto(
    @SerialName("work_time_entry_id") val id: String,
    @SerialName("work_time_entry_user_id") val userId: String,
    @SerialName("work_time_entry_date") val date: String,
    @SerialName("work_time_entry_work_start") val workStart: String,
    @SerialName("work_time_entry_work_end") val workEnd: String,
    // Empty string = no per-day override — mirrors the backend's
    // nullable-column-as-empty-string convention.
    @SerialName("work_time_entry_target_daily_hours") val targetDailyHours: String = "",
    // "1"/"0", same string-typed-boolean convention as fill_is_full_tank —
    // the almost-always-paid 15-minute morning break, added on top of the
    // work span rather than logged as a break (see WorkTimeEntryEntity).
    @SerialName("work_time_entry_paid_break") val paidBreak: String = "1",
    // "1"/"0" — CHF 18.- meal allowance owed for the day, see
    // WorkTimeCalculations.computeWage.
    @SerialName("work_time_entry_meal_allowance") val mealAllowance: String = "0",
    // Optional free-text note; empty string = none.
    @SerialName("work_time_entry_comment") val comment: String = "",
    @SerialName("breaks") val breaks: List<WorkTimeBreakDto> = emptyList(),
    // Computed server-side (see urs-backend's computeDailyTotals) — the
    // client never reimplements this formula.
    @SerialName("daily_total_hours") val dailyTotalHours: String = "",
    @SerialName("over_undertime_hours") val overUndertimeHours: String = "",
)

@Serializable
data class WorkTimeBreakPayload(
    @SerialName("work_time_break_start_time") val startTime: String,
    @SerialName("work_time_break_end_time") val endTime: String,
)

@Serializable
data class WorkTimeEntryPayload(
    @SerialName("work_time_entry_user_id") val userId: String,
    @SerialName("work_time_entry_date") val date: String,
    @SerialName("work_time_entry_work_start") val workStart: String,
    @SerialName("work_time_entry_work_end") val workEnd: String,
    @SerialName("work_time_entry_target_daily_hours") val targetDailyHours: String = "",
    // Always sent explicitly (no default) — unlike fill_is_full_tank this
    // field's "on" state is the common case, so relying on
    // encodeDefaults-omission would send nothing for most entries and the
    // backend's Go zero value (false) would silently disagree with it.
    @SerialName("work_time_entry_paid_break") val paidBreak: String,
    @SerialName("work_time_entry_meal_allowance") val mealAllowance: String,
    @SerialName("work_time_entry_comment") val comment: String = "",
    @SerialName("breaks") val breaks: List<WorkTimeBreakPayload> = emptyList(),
)

// GET /api/v1/getuser returns only the caller's own row (scoped
// server-side, see urs-backend#3) — the wage/tax fields below are never
// visible for any other user. See HouseholdUserDto for the all-users,
// name-only projection the member picker uses instead.
@Serializable
data class UserDto(
    @SerialName("user_id") val id: String,
    @SerialName("user_name") val userName: String = "",
    @SerialName("user_default_vehicle_id") val defaultVehicleId: String = "",
)

// GET /api/v1/household-users — the deliberately narrow projection for the
// household-member-picker use case (UrsShareSheet), which needs every
// user's name but never their wage/tax fields (see UserDto).
@Serializable
data class HouseholdUserDto(
    @SerialName("user_id") val id: String,
    @SerialName("user_name") val userName: String = "",
    @SerialName("user_firstname") val firstName: String = "",
    @SerialName("user_lastname") val lastName: String = "",
)

@Serializable
data class UserDefaultVehiclePayload(
    @SerialName("user_default_vehicle_id") val defaultVehicleId: String,
)

// GET/POST/PUT/DELETE /api/v1/user/{id}/employment-conditions
// (mcfx-urs/urs-backend#28). Unlike most DTOs here, the values are JSON
// numbers or null, not strings. A row applies from [validFrom] until the
// next row's [validFrom].
@Serializable
data class EmploymentConditionDto(
    @SerialName("employment_condition_id") val id: String,
    @SerialName("employment_condition_valid_from") val validFrom: String,
    @SerialName("employment_condition_hourly_wage") val hourlyWage: Double? = null,
    @SerialName("employment_condition_employment_percent") val employmentPercent: Double? = null,
    @SerialName("employment_condition_daily_target_hours") val dailyTargetHours: Double? = null,
    @SerialName("employment_condition_vacation_pay_surcharge_percent") val vacationPaySurchargePercent: Double? = null,
    @SerialName("employment_condition_holiday_surcharge_percent") val holidaySurchargePercent: Double? = null,
    @SerialName("employment_condition_thirteenth_month_surcharge_percent") val thirteenthMonthSurchargePercent: Double? = null,
    @SerialName("employment_condition_ahv_iv_eo_deduction_percent") val ahvIvEoDeductionPercent: Double? = null,
    @SerialName("employment_condition_alv_deduction_percent") val alvDeductionPercent: Double? = null,
    @SerialName("employment_condition_suva_nbu_deduction_percent") val suvaNbuDeductionPercent: Double? = null,
    @SerialName("employment_condition_ktg_deduction_percent") val ktgDeductionPercent: Double? = null,
)

/** POST/PUT body; PUT replaces every value, so null clears a field. */
@Serializable
data class EmploymentConditionPayload(
    @SerialName("employment_condition_valid_from") val validFrom: String,
    @SerialName("employment_condition_hourly_wage") val hourlyWage: Double?,
    @SerialName("employment_condition_employment_percent") val employmentPercent: Double?,
    @SerialName("employment_condition_daily_target_hours") val dailyTargetHours: Double?,
    @SerialName("employment_condition_vacation_pay_surcharge_percent") val vacationPaySurchargePercent: Double?,
    @SerialName("employment_condition_holiday_surcharge_percent") val holidaySurchargePercent: Double?,
    @SerialName("employment_condition_thirteenth_month_surcharge_percent") val thirteenthMonthSurchargePercent: Double?,
    @SerialName("employment_condition_ahv_iv_eo_deduction_percent") val ahvIvEoDeductionPercent: Double?,
    @SerialName("employment_condition_alv_deduction_percent") val alvDeductionPercent: Double?,
    @SerialName("employment_condition_suva_nbu_deduction_percent") val suvaNbuDeductionPercent: Double?,
    @SerialName("employment_condition_ktg_deduction_percent") val ktgDeductionPercent: Double?,
)

@Serializable
data class WorkTimeMonthOverrideDto(
    @SerialName("work_time_month_override_id") val id: String,
    @SerialName("work_time_month_override_user_id") val userId: String,
    @SerialName("work_time_month_override_year") val year: String,
    @SerialName("work_time_month_override_month") val month: String,
    @SerialName("work_time_month_override_days_worked") val daysWorked: String = "",
    @SerialName("work_time_month_override_bvg_amount") val bvgAmount: String = "",
)

@Serializable
data class WorkTimeMonthOverridePayload(
    @SerialName("work_time_month_override_days_worked") val daysWorked: String,
    @SerialName("work_time_month_override_bvg_amount") val bvgAmount: String,
)

@Serializable
data class BeerLogDto(
    @SerialName("beer_log_id") val id: String,
    @SerialName("beer_log_amount_ml") val amountMl: String,
    @SerialName("beer_log_date") val date: String,
)

@Serializable
data class BeerLogPayload(
    @SerialName("beer_log_amount_ml") val amountMl: String,
    @SerialName("beer_log_date") val date: String,
)

@Serializable
data class BeerLogDateUpdatePayload(
    @SerialName("beer_log_date") val date: String,
)

// Matches urs-backend's LocationHistory struct (src/web/locationHistory.go):
// every value is a string, same DB-column-as-a-string convention as every
// other DTO in this file. capturedAt uses "yyyy-MM-dd HH:mm:ss" (device
// local time, no timezone), matching BeerStats.DATE_FORMAT's convention for
// a combined date+time value sent to this backend — the backend parses it
// with Go's "2006-01-02 15:04:05" layout (see SelectLocationHistory).
@Serializable
data class LocationHistoryPayload(
    @SerialName("location_history_latitude") val latitude: String,
    @SerialName("location_history_longitude") val longitude: String,
    @SerialName("location_history_accuracy_m") val accuracyMeters: String = "",
    @SerialName("location_history_captured_at") val capturedAt: String,
)

// Kept to just the server-assigned id, the only field SyncManager actually
// reconciles against locally (see SyncManager.replayCreateLocationHistory).
@Serializable
data class LocationHistoryResponse(
    @SerialName("location_history_id") val id: String,
)

// GET /api/v1/location-history's response shape — same string-typed fields
// as LocationHistoryPayload, plus the server-assigned id (see
// LocationHistoryRepository.toEntity).
@Serializable
data class LocationHistoryDto(
    @SerialName("location_history_id") val id: String,
    @SerialName("location_history_latitude") val latitude: String,
    @SerialName("location_history_longitude") val longitude: String,
    @SerialName("location_history_accuracy_m") val accuracyMeters: String = "",
    @SerialName("location_history_captured_at") val capturedAt: String,
)

@Serializable
data class CatalogProductDeltaDto(
    @SerialName("items") val items: List<CatalogProductDto> = emptyList(),
    @SerialName("deleted_ids") val deletedIds: List<String> = emptyList(),
    @SerialName("cursor") val cursor: String,
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("full") val full: Boolean = false,
)

@Serializable
data class LocationHistoryDeltaDto(
    @SerialName("items") val items: List<LocationHistoryDto> = emptyList(),
    @SerialName("deleted_ids") val deletedIds: List<String> = emptyList(),
    @SerialName("cursor") val cursor: String,
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("full") val full: Boolean = false,
)

@Serializable
data class LoginPayload(
    @SerialName("user_name") val userName: String,
    @SerialName("password") val password: String,
)

@Serializable
data class RefreshPayload(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class ChangePasswordPayload(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String,
)

// expires_in is a genuine JSON number on the backend (computed seconds, not
// a DB column) — unlike every other DTO in this file, which is a string
// because it mirrors a DB column the backend always serializes as one.
@Serializable
data class TokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Int,
)

// Same shape for request and response — the backend's VehicleServiceTag
// (urs-backend, src/web/vehicleService.go) deliberately uses these full
// field names on both sides, not a shorter code/label pair.
@Serializable
data class VehicleServiceTagDto(
    @SerialName("vehicle_service_tag_code") val code: String,
    @SerialName("vehicle_service_tag_label") val label: String = "",
)

@Serializable
data class VehicleServiceDto(
    @SerialName("vehicle_service_id") val id: String,
    @SerialName("vehicle_service_vehicle_id") val vehicleId: String,
    @SerialName("vehicle_service_date") val date: String,
    @SerialName("vehicle_service_odometer") val odometer: String,
    @SerialName("vehicle_service_provider") val provider: String = "",
    @SerialName("vehicle_service_is_diy") val isDiy: String = "0",
    @SerialName("vehicle_service_notes") val notes: String = "",
    @SerialName("vehicle_service_cost_amount") val costAmount: String,
    @SerialName("vehicle_service_currency_code") val currencyCode: String = "CHF",
    @SerialName("vehicle_service_cost_amount_chf") val costAmountChf: String = "",
    @SerialName("vehicle_service_cost_amount_chf_locked") val costAmountChfLocked: String = "0",
    val tags: List<VehicleServiceTagDto> = emptyList(),
)

// Used for both create (POST) and update (PUT) — same shape on the
// backend (web.VehicleServiceRequest).
@Serializable
data class VehicleServicePayload(
    @SerialName("vehicle_service_vehicle_id") val vehicleId: String,
    @SerialName("vehicle_service_date") val date: String,
    @SerialName("vehicle_service_odometer") val odometer: String,
    @SerialName("vehicle_service_provider") val provider: String = "",
    @SerialName("vehicle_service_is_diy") val isDiy: String = "0",
    @SerialName("vehicle_service_notes") val notes: String = "",
    @SerialName("vehicle_service_cost_amount") val costAmount: String,
    @SerialName("vehicle_service_currency_code") val currencyCode: String = "CHF",
    val tags: List<VehicleServiceTagDto> = emptyList(),
)

@Serializable
data class BakePlanStepDto(
    @SerialName("bake_plan_step_id") val id: String,
    @SerialName("bake_plan_step_index") val index: String,
    @SerialName("bake_plan_step_label") val label: String,
    @SerialName("bake_plan_step_planned_at") val plannedAt: String,
    @SerialName("bake_plan_step_snoozed_at") val snoozedAt: String = "",
    @SerialName("bake_plan_step_done_at") val doneAt: String = "",
)

@Serializable
data class BakePlanDto(
    @SerialName("bake_plan_id") val id: String,
    @SerialName("bake_plan_user_id") val userId: String = "",
    @SerialName("bake_plan_template_key") val templateKey: String,
    @SerialName("bake_plan_anchor_at") val anchorAt: String,
    @SerialName("bake_plan_status") val status: String,
    @SerialName("bake_plan_completed_at") val completedAt: String = "",
    val steps: List<BakePlanStepDto> = emptyList(),
)

@Serializable
data class BakePlanStepCreatePayload(
    val index: String,
    val label: String,
    @SerialName("planned_at") val plannedAt: String,
)

@Serializable
data class BakePlanCreatePayload(
    @SerialName("template_key") val templateKey: String,
    @SerialName("anchor_at") val anchorAt: String,
    val steps: List<BakePlanStepCreatePayload>,
)

// Both fields optional — a client sends whichever it wants to change
// (done, snoozed_at, or both) in one request, matching the backend's single
// PATCH .../steps/{stepId} endpoint (web.BakePlanStepPatchRequest).
@Serializable
data class BakePlanStepPatchPayload(
    val done: Boolean? = null,
    @SerialName("snoozed_at") val snoozedAt: String? = null,
)

// Server-assigned and never changes once created (GitHub issue #85 /
// mcfx-urs/urs-backend#7, extended to Kanban card tags by mcfx-urs/urs-backend#11
// — Notes and Kanban now share one per-user tag pool/color) - the client
// only ever sends a tag's name (see NoteCreatePayload/KanbanCardCreatePayload
// below), never a color.
@Serializable
data class TagDto(
    val name: String,
    val color: String,
    // Present on delta pulls only; identifies the tag for merges.
    @SerialName("tag_id") val tagId: String? = null,
    // Pool of the tag (mcfx-urs/urs-backend#26): note, kanban, asset or store.
    val domain: String = "note",
)

// Request body for PUT /api/v1/tags/{name}; a null field is not sent and stays unchanged.
@Serializable
data class TagUpdatePayload(
    val name: String? = null,
    val color: String? = null,
)

@Serializable
data class NoteDto(
    @SerialName("note_id") val id: String,
    @SerialName("note_user_id") val userId: String = "",
    @SerialName("note_title") val title: String,
    @SerialName("note_content") val content: String = "",
    @SerialName("note_reminder_at") val reminderAt: String = "",
    @SerialName("note_status") val status: String,
    @SerialName("note_completed_at") val completedAt: String = "",
    val tags: List<TagDto> = emptyList(),
)

// Shared by POST /api/v1/note (create) and PUT /api/v1/note/{id} (update) —
// same body shape both ways (web.NoteCreateRequest).
@Serializable
data class NoteCreatePayload(
    val title: String,
    val content: String,
    @SerialName("reminder_at") val reminderAt: String? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
data class NoteStatusPatchPayload(
    val status: String,
)

// Body/response shape for the admin log-level endpoints. The JSON key
// already matches the field name, so no @SerialName is needed.
@Serializable
data class LogLevelDto(
    val level: String,
)

@Serializable
data class TrackerTypeDto(
    @SerialName("tracker_type_id") val id: String,
    @SerialName("tracker_type_user_id") val userId: String = "",
    @SerialName("tracker_type_domain_id") val domainId: String = "",
    @SerialName("tracker_type_name") val name: String,
    @SerialName("tracker_type_color") val color: String,
    @SerialName("tracker_type_icon") val icon: String,
    @SerialName("tracker_type_calendar") val calendar: String = "",
    @SerialName("tracker_type_expected_interval_days") val expectedIntervalDays: String = "",
    @SerialName("tracker_type_archived_at") val archivedAt: String = "",
    @SerialName("tracker_type_last_exported_at") val lastExportedAt: String = "",
)

// Shared by POST and PUT /api/v1/tracker-type — same body shape both ways.
@Serializable
data class TrackerTypePayload(
    @SerialName("tracker_type_domain_id") val domainId: String = "",
    @SerialName("tracker_type_name") val name: String,
    @SerialName("tracker_type_color") val color: String,
    @SerialName("tracker_type_icon") val icon: String,
    @SerialName("tracker_type_calendar") val calendar: String = "",
    @SerialName("tracker_type_expected_interval_days") val expectedIntervalDays: String = "",
)

@Serializable
data class TrackerEventDto(
    @SerialName("tracker_event_id") val id: String,
    @SerialName("tracker_event_user_id") val userId: String = "",
    @SerialName("tracker_event_tracker_type_id") val trackerTypeId: String,
    @SerialName("tracker_event_occurred_on") val occurredOn: String,
    @SerialName("tracker_event_occurred_on_end") val occurredOnEnd: String = "",
    @SerialName("tracker_event_occurred_at") val occurredAt: String = "",
    @SerialName("tracker_event_occurred_at_end") val occurredAtEnd: String = "",
    @SerialName("tracker_event_note") val note: String = "",
    @SerialName("tracker_event_source") val source: String = "manual",
)

// Shared by POST and PUT /api/v1/tracker-event.
@Serializable
data class TrackerEventPayload(
    @SerialName("tracker_event_tracker_type_id") val trackerTypeId: String,
    @SerialName("tracker_event_occurred_on") val occurredOn: String,
    @SerialName("tracker_event_occurred_on_end") val occurredOnEnd: String = "",
    @SerialName("tracker_event_occurred_at") val occurredAt: String = "",
    @SerialName("tracker_event_occurred_at_end") val occurredAtEnd: String = "",
    @SerialName("tracker_event_note") val note: String = "",
    @SerialName("tracker_event_source") val source: String = "manual",
)

// --- Journal domains (GitHub issue #83) ---

@Serializable
data class TrackerDomainDto(
    @SerialName("journal_domain_id") val id: String,
    @SerialName("journal_domain_user_id") val userId: String = "",
    @SerialName("journal_domain_name") val name: String,
    @SerialName("journal_domain_color") val color: String,
    @SerialName("journal_domain_icon") val icon: String,
    @SerialName("journal_domain_position") val position: Int = 0,
)

// Shared by POST and PUT /api/v1/journal-domain.
@Serializable
data class TrackerDomainPayload(
    @SerialName("journal_domain_name") val name: String,
    @SerialName("journal_domain_color") val color: String,
    @SerialName("journal_domain_icon") val icon: String,
)

@Serializable
data class KanbanBoardDto(
    @SerialName("kanban_board_id") val id: String,
    @SerialName("kanban_board_user_id") val userId: String = "",
    @SerialName("kanban_board_name") val name: String,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

/** `GET /api/v1/kanban/board/{id}` — the board's own fields plus its full column/card tree. */
@Serializable
data class KanbanBoardDetailDto(
    @SerialName("kanban_board_id") val id: String,
    @SerialName("kanban_board_user_id") val userId: String = "",
    @SerialName("kanban_board_name") val name: String,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val columns: List<KanbanColumnDto> = emptyList(),
)

@Serializable
data class KanbanColumnDto(
    @SerialName("kanban_column_id") val id: String,
    @SerialName("kanban_column_board_id") val boardId: String,
    @SerialName("kanban_column_name") val name: String,
    @SerialName("kanban_column_default_tag_name") val defaultTagName: String = "",
    @SerialName("kanban_column_index") val index: Int = 0,
    val cards: List<KanbanCardDto> = emptyList(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class KanbanCardDto(
    @SerialName("kanban_card_id") val id: String,
    @SerialName("kanban_card_column_id") val columnId: String,
    @SerialName("kanban_card_note_id") val noteId: String = "",
    @SerialName("kanban_card_title") val title: String,
    @SerialName("kanban_card_description") val description: String = "",
    @SerialName("kanban_card_due_date") val dueDate: String = "",
    @SerialName("kanban_card_priority") val priority: String = "medium",
    @SerialName("kanban_card_index") val index: Int = 0,
    val tags: List<TagDto> = emptyList(),
    val checklist: List<KanbanChecklistItemDto> = emptyList(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class KanbanChecklistItemDto(
    @SerialName("kanban_checklist_item_id") val id: String,
    @SerialName("kanban_checklist_item_card_id") val cardId: String = "",
    @SerialName("kanban_checklist_item_text") val text: String,
    @SerialName("kanban_checklist_item_done") val done: Boolean = false,
    @SerialName("kanban_checklist_item_index") val index: Int = 0,
)

@Serializable
data class KanbanBoardCreatePayload(val name: String)

/** Shared shape for board/column rename requests — the JSON key already matches the field name. */
@Serializable
data class KanbanBoardRenamePayload(val name: String, @SerialName("updated_at") val updatedAt: String)

@Serializable
data class KanbanColumnCreatePayload(
    @SerialName("board_id") val boardId: String,
    val name: String,
    @SerialName("default_tag") val defaultTag: String = "",
)

@Serializable
data class KanbanColumnRenamePayload(
    val name: String,
    @SerialName("default_tag") val defaultTag: String = "",
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class KanbanColumnMovePayload(val index: Int)

@Serializable
data class KanbanCardCreatePayload(
    @SerialName("column_id") val columnId: String,
    val title: String,
    val description: String = "",
    @SerialName("due_date") val dueDate: String = "",
    val priority: String = "medium",
    @SerialName("note_id") val noteId: String = "",
    val tags: List<String> = emptyList(),
)

// Shared by PUT /api/v1/kanban/card/{id} — column/index are untouched by
// this endpoint, see KanbanCardMovePayload for repositioning.
@Serializable
data class KanbanCardUpdatePayload(
    val title: String,
    val description: String = "",
    @SerialName("due_date") val dueDate: String = "",
    val priority: String = "medium",
    @SerialName("note_id") val noteId: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class KanbanCardMovePayload(@SerialName("column_id") val columnId: String, val index: Int)

@Serializable
data class KanbanChecklistItemCreatePayload(@SerialName("card_id") val cardId: String, val text: String)

@Serializable
data class KanbanChecklistItemUpdatePayload(val text: String, val done: Boolean)

// --- Assets (mcfx-urs/urs-android#89) ---

// Assets' own per-user tag pool entry — deliberately separate from the
// shared Notes/Kanban TagDto (mcfx-urs/urs-backend#11), no color.
@Serializable
data class AssetTagDto(val name: String)

@Serializable
data class AssetComponentDto(
    @SerialName("asset_component_id") val id: String = "",
    @SerialName("asset_component_description") val description: String,
    @SerialName("asset_component_manufacturer") val manufacturer: String = "",
    @SerialName("asset_component_price") val price: String,
    @SerialName("asset_component_purchase_date") val purchaseDate: String,
    @SerialName("asset_component_dealer") val dealer: String = "",
)

@Serializable
data class AssetCommentDto(
    @SerialName("asset_comment_id") val id: String = "",
    @SerialName("asset_comment_text") val text: String,
    @SerialName("asset_comment_date") val date: String,
)

@Serializable
data class AssetDto(
    @SerialName("asset_id") val id: String,
    @SerialName("asset_user_id") val userId: String = "",
    @SerialName("asset_name") val name: String,
    @SerialName("asset_category") val category: String,
    @SerialName("asset_location") val location: String = "",
    @SerialName("asset_status") val status: String = "active",
    @SerialName("asset_total_value") val totalValue: String = "0.00",
    val components: List<AssetComponentDto> = emptyList(),
    val comments: List<AssetCommentDto> = emptyList(),
    val tags: List<AssetTagDto> = emptyList(),
    @SerialName("created_at") val created: String = "",
    @SerialName("updated_at") val updated: String = "",
)

// Creating an asset accepts its initial components inline in the same
// request — see OutboxAssetPayload's doc comment.
@Serializable
data class AssetCreatePayload(
    @SerialName("asset_name") val name: String,
    @SerialName("asset_category") val category: String,
    @SerialName("asset_location") val location: String = "",
    val components: List<AssetComponentDto> = emptyList(),
    val tags: List<String> = emptyList(),
)

@Serializable
data class AssetUpdatePayload(
    @SerialName("asset_name") val name: String,
    @SerialName("asset_category") val category: String,
    @SerialName("asset_location") val location: String = "",
    @SerialName("asset_status") val status: String,
    val tags: List<String> = emptyList(),
)

@Serializable
data class AssetComponentCreatePayload(
    @SerialName("asset_id") val assetId: String,
    @SerialName("asset_component_description") val description: String,
    @SerialName("asset_component_manufacturer") val manufacturer: String = "",
    @SerialName("asset_component_price") val price: String,
    @SerialName("asset_component_purchase_date") val purchaseDate: String,
    @SerialName("asset_component_dealer") val dealer: String = "",
)

@Serializable
data class AssetComponentUpdatePayload(
    @SerialName("asset_component_description") val description: String,
    @SerialName("asset_component_manufacturer") val manufacturer: String = "",
    @SerialName("asset_component_price") val price: String,
    @SerialName("asset_component_purchase_date") val purchaseDate: String,
    @SerialName("asset_component_dealer") val dealer: String = "",
)

@Serializable
data class AssetCommentCreatePayload(
    @SerialName("asset_id") val assetId: String,
    @SerialName("asset_comment_text") val text: String,
    @SerialName("asset_comment_date") val date: String,
)

@Serializable
data class AssetCommentUpdatePayload(
    @SerialName("asset_comment_text") val text: String,
    @SerialName("asset_comment_date") val date: String,
)

// --- Body measurements (mcfx-urs/urs-android#128) ---

// Same shape for responses and for create/update requests; null values are omitted when encoding.
@Serializable
data class BodyMeasurementDto(
    @SerialName("body_measurement_id") val id: String = "",
    @SerialName("body_measurement_measured_at") val measuredAt: String,
    @SerialName("body_measurement_weight_kg") val weightKg: Double? = null,
    @SerialName("body_measurement_fat_percent") val fatPercent: Double? = null,
    @SerialName("body_measurement_muscle_percent") val musclePercent: Double? = null,
    @SerialName("body_measurement_water_percent") val waterPercent: Double? = null,
    @SerialName("body_measurement_bone_kg") val boneKg: Double? = null,
    @SerialName("body_measurement_bmi") val bmi: Double? = null,
    @SerialName("body_measurement_pulse_bpm") val pulseBpm: Int? = null,
)

// --- Reminders (mcfx-urs/urs-android#126) ---

// Same shape for responses and for create/update requests.
@Serializable
data class UserReminderDto(
    @SerialName("reminder_id") val id: String = "",
    @SerialName("reminder_title") val title: String,
    @SerialName("reminder_remind_at") val remindAt: String,
    @SerialName("reminder_status") val status: String = "open",
)

// --- Voice memos (mcfx-urs/urs-android#122) ---

@Serializable
data class VoiceMemoResponseDto(
    @SerialName("voice_memo_id") val id: String = "",
    val note: NoteDto,
    val text: String = "",
    @SerialName("reminder_at") val reminderAt: String = "",
    val transcript: String = "",
)

/** The 422 answer when no reminder could be extracted: `no_time`, `no_content` or `time_in_past`. */
@Serializable
data class VoiceMemoErrorDto(val error: String = "", val transcript: String = "")
