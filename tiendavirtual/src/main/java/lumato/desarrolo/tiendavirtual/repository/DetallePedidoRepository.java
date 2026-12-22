package lumato.desarrolo.tiendavirtual.repository;

import lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO;
import lumato.desarrolo.tiendavirtual.model.DetallePedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Long> {

    // Solo cuenta lo cobrado
    String COBRADO = "ped.estado IN (lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.PAGADO, "
            + "lumato.desarrolo.tiendavirtual.model.enums.EstadoPedido.ENTREGADO) ";

    // El costo guardado en la venta; en las viejas, el actual del producto. NULL si no tiene (0 es "sin cargar")
    String COSTO = "COALESCE(d.costoUnitario, NULLIF(prod.ppp, 0))";
    String VENDIDO = "SUM(d.cantidad * d.precioUnitario)";
    String VENDIDO_CON_COSTO = "SUM(CASE WHEN " + COSTO + " IS NULL THEN 0.0 ELSE d.cantidad * d.precioUnitario END)";
    String COSTO_TOTAL = "SUM(CASE WHEN " + COSTO + " IS NULL THEN 0.0 ELSE d.cantidad * " + COSTO + " END)";

    // [pedidoId, unidades, vendido, vendido con costo, costo, renglones con costo estimado]
    @Query("SELECT ped.id, SUM(CAST(d.cantidad AS long)), " + VENDIDO + ", " + VENDIDO_CON_COSTO + ", " + COSTO_TOTAL + ", "
            + "SUM(CASE WHEN d.costoUnitario IS NULL AND prod.ppp > 0 THEN 1L ELSE 0L END) "
            + "FROM DetallePedido d JOIN d.producto prod JOIN d.pedido ped "
            + "WHERE ped.negocio.id = :negocioId AND ped.fechaPedido >= :inicio AND ped.fechaPedido <= :fin AND " + COBRADO
            + "GROUP BY ped.id")
    List<Object[]> totalesPorPedido(@Param("inicio") LocalDateTime inicio, @Param("fin") LocalDateTime fin,
                                    @Param("negocioId") Long negocioId);

    // [productoId, nombre, categoría, unidades, vendido, vendido con costo, costo]
    @Query("SELECT prod.id, prod.nombre, cat.nombre, SUM(CAST(d.cantidad AS long)), " + VENDIDO + ", " + VENDIDO_CON_COSTO + ", " + COSTO_TOTAL + " "
            + "FROM DetallePedido d JOIN d.producto prod JOIN d.pedido ped JOIN prod.subcategoria sub JOIN sub.categoria cat "
            + "WHERE ped.negocio.id = :negocioId AND ped.fechaPedido >= :inicio AND ped.fechaPedido <= :fin AND " + COBRADO
            + "GROUP BY prod.id, prod.nombre, cat.nombre")
    List<Object[]> totalesPorProducto(@Param("inicio") LocalDateTime inicio, @Param("fin") LocalDateTime fin,
                                      @Param("negocioId") Long negocioId);

    // Lo que se vendió de cada producto con control de stock: [productoId, nombre, stock, unidades]
    @Query("SELECT prod.id, prod.nombre, COALESCE(prod.stock, 0), SUM(CAST(d.cantidad AS long)) "
            + "FROM DetallePedido d JOIN d.producto prod JOIN d.pedido ped "
            + "WHERE ped.negocio.id = :negocioId AND ped.fechaPedido >= :inicio AND prod.controlarStock = true AND " + COBRADO
            + "GROUP BY prod.id, prod.nombre, prod.stock")
    List<Object[]> ritmoDeVenta(@Param("inicio") LocalDateTime inicio, @Param("negocioId") Long negocioId);

    @Query("SELECT new lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO(prod.nombre, SUM(CAST(d.cantidad AS long)), " + VENDIDO + ", "
            + "SUM(d.cantidad * (d.precioUnitario - " + COSTO + ")), MAX(ped.fechaPedido)) "
            + "FROM DetallePedido d JOIN d.producto prod JOIN d.pedido ped "
            + "WHERE ped.negocio.id = :negocioId AND prod.id = :productoId AND " + COBRADO
            + "GROUP BY prod.id, prod.nombre")
    Optional<ProductoStatDTO> historialDeProducto(@Param("productoId") Long productoId, @Param("negocioId") Long negocioId);
}
