package com.woxloi.serverreplay.analytics

/** 解析結果の上限と入力検証。Bukkit に依存しない。 */
object AnalyticsLimits {

    const val MAX_TEXT_LENGTH = 64
    const val MAX_PARTICIPANTS = 256
    const val MAX_BLOCK_TYPES = 256
    const val MAX_HEATMAP_CELLS = 1024
    const val DEFAULT_CELL_SIZE = 16
    const val MIN_CELL_SIZE = 1
    const val MAX_CELL_SIZE = 256
    const val MAX_COORDINATE = 30_000_000
    const val MIN_BLOCK_Y = -64
    const val MAX_BLOCK_Y = 319

    private val CONTROL_CHARACTERS = Regex("[\\u0000-\\u001F\\u007F]")

    fun isSafeText(value: String?): Boolean =
        !value.isNullOrBlank() &&
            value.length <= MAX_TEXT_LENGTH &&
            !CONTROL_CHARACTERS.containsMatchIn(value)

    fun requireSafeText(value: String, label: String) {
        require(isSafeText(value)) {
            "$label は空でなく、${MAX_TEXT_LENGTH} 文字以内の安全な文字列でなければなりません。"
        }
    }

    fun requireCellSize(cellSize: Int) {
        require(cellSize in MIN_CELL_SIZE..MAX_CELL_SIZE) {
            "ヒートマップのセル尺寸は $MIN_CELL_SIZE 以上 $MAX_CELL_SIZE 以下でなければなりません。"
        }
    }

    fun isSafeCoordinate(x: Int, y: Int, z: Int): Boolean =
        x in -MAX_COORDINATE..MAX_COORDINATE &&
            y in MIN_BLOCK_Y..MAX_BLOCK_Y &&
            z in -MAX_COORDINATE..MAX_COORDINATE
}
