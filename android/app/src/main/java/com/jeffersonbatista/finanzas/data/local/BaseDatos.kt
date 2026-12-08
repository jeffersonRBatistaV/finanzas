package com.jeffersonbatista.finanzas.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoriaDao {
    @Query("SELECT * FROM categorias WHERE borrado = 0 ORDER BY orden, nombre")
    fun observar(): Flow<List<Categoria>>

    @Query("SELECT * FROM categorias WHERE borrado = 0 ORDER BY orden, nombre")
    suspend fun todas(): List<Categoria>

    @Query("SELECT * FROM categorias WHERE pendiente = 1")
    suspend fun pendientes(): List<Categoria>

    @Query("UPDATE categorias SET pendiente = 0 WHERE id = :id AND actualizado = :actualizado")
    suspend fun marcarEnviada(id: String, actualizado: Long)

    @Query("SELECT COUNT(*) FROM categorias")
    suspend fun cuantas(): Int

    @Upsert
    suspend fun guardar(filas: List<Categoria>)
}

@Dao
interface ReglaDao {
    @Query("SELECT * FROM reglas WHERE borrado = 0")
    suspend fun todas(): List<Regla>

    @Query("SELECT * FROM reglas WHERE pendiente = 1")
    suspend fun pendientes(): List<Regla>

    @Query("UPDATE reglas SET pendiente = 0 WHERE id = :id AND actualizado = :actualizado")
    suspend fun marcarEnviada(id: String, actualizado: Long)

    /** Las reglas de fábrica se reemplazan por las del servidor en la primera sincronización. */
    @Query("DELETE FROM reglas WHERE id LIKE 'semilla-%'")
    suspend fun borrarSemilla()

    @Upsert
    suspend fun guardar(filas: List<Regla>)
}

@Dao
interface TransaccionDao {
    @Query(
        "SELECT * FROM transacciones WHERE borrado = 0 AND duplicado_de IS NULL " +
            "AND fecha BETWEEN :desde AND :hasta ORDER BY fecha DESC, actualizado DESC",
    )
    fun observarEntre(desde: String, hasta: String): Flow<List<Transaccion>>

    @Query("SELECT * FROM transacciones WHERE borrado = 0")
    fun observarTodas(): Flow<List<Transaccion>>

    @Query("SELECT * FROM transacciones WHERE borrado = 1 ORDER BY actualizado DESC LIMIT 50")
    fun observarBorradas(): Flow<List<Transaccion>>

    @Query("SELECT * FROM transacciones WHERE borrado = 0")
    suspend fun todas(): List<Transaccion>

    @Query("SELECT * FROM transacciones WHERE id = :id")
    suspend fun porId(id: String): Transaccion?

    @Query(
        "SELECT * FROM transacciones WHERE borrado = 0 AND duplicado_de IS NULL " +
            "AND tipo IN ('gasto','consumo_credito') AND fecha BETWEEN :desde AND :hasta",
    )
    suspend fun candidatosEntre(desde: String, hasta: String): List<Transaccion>

    @Query("SELECT * FROM transacciones WHERE pendiente = 1")
    suspend fun pendientes(): List<Transaccion>

    @Query("SELECT id FROM transacciones WHERE pendiente = 1")
    suspend fun idsPendientes(): List<String>

    @Query("SELECT * FROM transacciones WHERE alertada = 0")
    suspend fun sinAlertar(): List<Transaccion>

    @Query("UPDATE transacciones SET alertada = 1 WHERE id IN (:ids)")
    suspend fun marcarAlertadas(ids: List<String>)

    @Query("UPDATE transacciones SET alertada = 1")
    suspend fun marcarTodasAlertadas()

    @Query("UPDATE transacciones SET pendiente = 0 WHERE id = :id AND actualizado = :actualizado")
    suspend fun marcarEnviada(id: String, actualizado: Long)

    @Upsert
    suspend fun guardar(filas: List<Transaccion>)
}

@Dao
interface CorteDao {
    @Query("SELECT * FROM cortes_tarjeta WHERE borrado = 0 ORDER BY fecha_limite DESC")
    fun observar(): Flow<List<CorteTarjeta>>

    @Query("SELECT * FROM cortes_tarjeta WHERE pendiente = 1")
    suspend fun pendientes(): List<CorteTarjeta>

    @Query("UPDATE cortes_tarjeta SET pendiente = 0 WHERE id = :id AND actualizado = :actualizado")
    suspend fun marcarEnviada(id: String, actualizado: Long)

    @Upsert
    suspend fun guardar(filas: List<CorteTarjeta>)
}

@Dao
interface AporteDao {
    @Query("SELECT * FROM aportes_ahorro WHERE borrado = 0 ORDER BY fecha DESC")
    fun observar(): Flow<List<AporteAhorro>>

    @Query("SELECT * FROM aportes_ahorro WHERE pendiente = 1")
    suspend fun pendientes(): List<AporteAhorro>

    @Query("UPDATE aportes_ahorro SET pendiente = 0 WHERE id = :id AND actualizado = :actualizado")
    suspend fun marcarEnviada(id: String, actualizado: Long)

    @Upsert
    suspend fun guardar(filas: List<AporteAhorro>)
}

@Dao
interface ConfigDao {
    @Query("SELECT * FROM config WHERE borrado = 0")
    fun observar(): Flow<List<ConfigValor>>

    @Query("SELECT * FROM config WHERE borrado = 0")
    suspend fun todas(): List<ConfigValor>

    @Query("SELECT * FROM config WHERE pendiente = 1")
    suspend fun pendientes(): List<ConfigValor>

    @Query("UPDATE config SET pendiente = 0 WHERE id = :id AND actualizado = :actualizado")
    suspend fun marcarEnviada(id: String, actualizado: Long)

    @Upsert
    suspend fun guardar(filas: List<ConfigValor>)
}

@Database(
    entities = [Categoria::class, Regla::class, Transaccion::class, CorteTarjeta::class, AporteAhorro::class, ConfigValor::class],
    version = 1,
    exportSchema = true,
)
abstract class BaseDatos : RoomDatabase() {
    abstract fun categorias(): CategoriaDao
    abstract fun reglas(): ReglaDao
    abstract fun transacciones(): TransaccionDao
    abstract fun cortes(): CorteDao
    abstract fun aportes(): AporteDao
    abstract fun config(): ConfigDao

    companion object {
        fun crear(context: Context): BaseDatos =
            Room.databaseBuilder(context, BaseDatos::class.java, "finanzas.db").build()
    }
}
