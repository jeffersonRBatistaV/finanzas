package com.jeffersonbatista.finanzas.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/*
 * Las tablas son las mismas del servidor, con dos campos solo locales:
 * - pendiente: hay cambios que todavía no se enviaron.
 * - alertada: ya se evaluó para alertas de tope.
 * `actualizado` guarda la marca del servidor o, si se editó en el celular, la hora local.
 */

/** El servidor manda 0/1 para los booleanos; aquí se aceptan ambos formatos. */
object BoolFlexible : KSerializer<Boolean> {
    override val descriptor = PrimitiveSerialDescriptor("BoolFlexible", PrimitiveKind.BOOLEAN)
    override fun serialize(encoder: Encoder, value: Boolean) = encoder.encodeBoolean(value)
    override fun deserialize(decoder: Decoder): Boolean {
        val p = (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive
        return p.booleanOrNull ?: (p.int != 0)
    }
}

@Serializable
@Entity(tableName = "categorias")
data class Categoria(
    @PrimaryKey val id: String,
    val nombre: String,
    @SerialName("tope_centavos") @ColumnInfo(name = "tope_centavos") val topeCentavos: Long? = null,
    val orden: Int = 0,
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
)

@Serializable
@Entity(tableName = "reglas")
data class Regla(
    @PrimaryKey val id: String,
    val patron: String,
    @SerialName("categoria_id") @ColumnInfo(name = "categoria_id") val categoriaId: String,
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
)

@Serializable
@Entity(tableName = "transacciones", indices = [Index("fecha"), Index("pendiente")])
data class Transaccion(
    @PrimaryKey val id: String,
    /** gasto | reembolso | pago_tarjeta | consumo_credito */
    val tipo: String,
    @SerialName("monto_centavos") @ColumnInfo(name = "monto_centavos") val montoCentavos: Long,
    val moneda: String = "DOP",
    /** AAAA-MM-DD */
    val fecha: String,
    val comercio: String = "",
    val alias: String = "",
    @SerialName("categoria_id") @ColumnInfo(name = "categoria_id") val categoriaId: String? = null,
    @SerialName("categoria_manual") @ColumnInfo(name = "categoria_manual")
    @Serializable(with = BoolFlexible::class) val categoriaManual: Boolean = false,
    /** popular | paypal_correo | paypal_notif | manual */
    val fuente: String = "manual",
    @SerialName("id_externo") @ColumnInfo(name = "id_externo") val idExterno: String? = null,
    val tarjeta: String = "",
    @SerialName("duplicado_de") @ColumnInfo(name = "duplicado_de") val duplicadoDe: String? = null,
    val nota: String = "",
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
    @Transient val alertada: Boolean = false,
    /** División en categorías: JSON [{"categoria_id","monto_centavos"}]; el resto queda en la principal. */
    @ColumnInfo(defaultValue = "") val partes: String = "",
)

@Serializable
data class Parte(
    @SerialName("categoria_id") val categoriaId: String,
    @SerialName("monto_centavos") val montoCentavos: Long,
)

@Serializable
@Entity(tableName = "cortes_tarjeta")
data class CorteTarjeta(
    @PrimaryKey val id: String,
    @SerialName("balance_centavos") @ColumnInfo(name = "balance_centavos") val balanceCentavos: Long,
    @SerialName("fecha_limite") @ColumnInfo(name = "fecha_limite") val fechaLimite: String,
    val tarjeta: String = "",
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
)

@Serializable
@Entity(tableName = "aportes_ahorro")
data class AporteAhorro(
    @PrimaryKey val id: String,
    val fecha: String,
    @SerialName("monto_centavos") @ColumnInfo(name = "monto_centavos") val montoCentavos: Long,
    val nota: String = "",
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
    @SerialName("meta_id") @ColumnInfo(name = "meta_id", defaultValue = "emergencia") val metaId: String = META_EMERGENCIA,
)

const val META_EMERGENCIA = "emergencia"

/** Meta de ahorro (fondo de emergencia, viaje, carro…). */
@Serializable
@Entity(tableName = "metas")
data class Meta(
    @PrimaryKey val id: String,
    val nombre: String,
    @SerialName("meta_centavos") @ColumnInfo(name = "meta_centavos") val metaCentavos: Long,
    @SerialName("aporte_mensual_centavos") @ColumnInfo(name = "aporte_mensual_centavos") val aporteMensualCentavos: Long = 0,
    val orden: Int = 0,
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
)

@Serializable
@Entity(tableName = "config")
data class ConfigValor(
    @PrimaryKey val id: String,
    val valor: String,
    val actualizado: Long = 0,
    @Serializable(with = BoolFlexible::class) val borrado: Boolean = false,
    @Transient val pendiente: Boolean = false,
)
