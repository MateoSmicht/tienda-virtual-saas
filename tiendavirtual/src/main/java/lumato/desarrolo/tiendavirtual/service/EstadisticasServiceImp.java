package lumato.desarrolo.tiendavirtual.service;

import lumato.desarrolo.tiendavirtual.dto.ProductoStatDTO;
import lumato.desarrolo.tiendavirtual.dto.ResumenInicioDTO;
import lumato.desarrolo.tiendavirtual.dto.ResumenInicioDTO.ParaReponer;
import lumato.desarrolo.tiendavirtual.dto.ResumenPeriodoDTO;
import lumato.desarrolo.tiendavirtual.dto.ResumenPeriodoDTO.*;
import lumato.desarrolo.tiendavirtual.dto.StockParadoDTO;
import lumato.desarrolo.tiendavirtual.model.enums.MetodoPago;
import lumato.desarrolo.tiendavirtual.repository.DetallePedidoRepository;
import lumato.desarrolo.tiendavirtual.repository.MovimientoStockRepository;
import lumato.desarrolo.tiendavirtual.repository.PedidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class EstadisticasServiceImp implements EstadisticasService {

    static final int MAXIMO_DIAS = 366;
    private static final int DIAS_POR_DIA = 62; // hasta acá una columna por día; más largo, por semana
    private static final int DIAS_RITMO = 14;
    private static final int DIAS_PARA_REPONER = 7;
    private static final int DIAS_STOCK_PARADO = 60;
    private static final int TOPE_LISTAS = 10;

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    private static final DateTimeFormatter CORTA = DateTimeFormatter.ofPattern("d/M", ES_AR);
    private static final DateTimeFormatter LARGA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES_AR);

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private DetallePedidoRepository detallePedidoRepository;

    @Autowired
    private MovimientoStockRepository movimientoStockRepository;

    @Autowired
    private AuthService authService;

    // Una venta cobrada, con sus renglones ya sumados
    private record Venta(LocalDateTime fecha, double total, MetodoPago metodo, boolean online, double envio, double servicio,
                         long unidades, double productos, double conCosto, double costo, boolean estimado) {
        double ganancia() { return conCosto - costo; }
    }

    // ---------- Inicio ----------

    @Override
    public ResumenInicioDTO resumenInicio() {
        Long negocioId = negocioId();
        LocalDateTime ahora = LocalDateTime.now();
        LocalDate hoy = ahora.toLocalDate();

        Object[] porCobrar = pedidoRepository.pedidosWebPorCobrar(negocioId).get(0);
        List<ParaReponer> reponer = paraReponer(ahora, negocioId);

        return new ResumenInicioDTO(
                totales(ventas(hoy.atStartOfDay(), ahora, negocioId)),
                totales(ventas(hoy.minusDays(1).atStartOfDay(), ahora.minusDays(1), negocioId)),
                totales(ventas(hoy.withDayOfMonth(1).atStartOfDay(), ahora, negocioId)),
                pedidoRepository.contarPedidosWebPorPreparar(negocioId),
                numero(porCobrar[0]).longValue(),
                redondear(numero(porCobrar[1]).doubleValue()),
                pedidoRepository.contarCobrosParaRevisar(ahora.minusDays(30), negocioId),
                reponer.size(),
                reponer.stream().limit(6).toList());
    }

    private List<ParaReponer> paraReponer(LocalDateTime ahora, Long negocioId) {
        return detallePedidoRepository.ritmoDeVenta(ahora.minusDays(DIAS_RITMO), negocioId).stream()
                .map(f -> {
                    int stock = Math.max(0, numero(f[2]).intValue());
                    long vendidos = numero(f[3]).longValue();
                    int dias = vendidos <= 0 ? Integer.MAX_VALUE : (int) (stock * (long) DIAS_RITMO / vendidos);
                    return new ParaReponer((Long) f[0], (String) f[1], stock, vendidos, dias);
                })
                .filter(p -> p.diasRestantes() <= DIAS_PARA_REPONER)
                .sorted(Comparator.comparingInt(ParaReponer::diasRestantes)
                        .thenComparing(Comparator.comparingLong(ParaReponer::vendidos).reversed()))
                .toList();
    }

    // ---------- Estadísticas ----------

    @Override
    public ResumenPeriodoDTO resumenPeriodo(LocalDate desde, LocalDate hasta) {
        long dias = ChronoUnit.DAYS.between(desde, hasta) + 1;
        if (dias < 1) throw new IllegalArgumentException("La fecha de inicio tiene que ser anterior a la de fin.");
        if (dias > MAXIMO_DIAS) throw new IllegalArgumentException("Elegí un período de hasta un año.");

        Long negocioId = negocioId();
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime inicio = desde.atStartOfDay();
        LocalDateTime fin = hasta.atTime(LocalTime.MAX);
        // Comparar un día por la mitad contra uno entero siempre daría que se vendió menos
        LocalDateTime corte = fin.isAfter(ahora) && !inicio.isAfter(ahora) ? ahora : fin;

        List<Venta> ventas = ventas(inicio, fin, negocioId);
        // Si el local todavía no usaba el sistema al empezar el período anterior, la comparación engaña
        LocalDateTime primeraVenta = pedidoRepository.fechaPrimeraVenta(negocioId);
        boolean comparable = primeraVenta != null && primeraVenta.isBefore(inicio.minusDays(dias - 1));
        Totales anterior = comparable ? totales(ventas(inicio.minusDays(dias), corte.minusDays(dias), negocioId)) : null;

        List<Object[]> filas = detallePedidoRepository.totalesPorProducto(inicio, fin, negocioId);
        List<ProductoVendido> productos = filas.stream().map(EstadisticasServiceImp::producto).toList();

        long[] porHora = new long[24];
        ventas.forEach(v -> porHora[v.fecha().getHour()]++);

        String agrupado = dias == 1 ? "HORA" : dias <= DIAS_POR_DIA ? "DIA" : "SEMANA";
        return new ResumenPeriodoDTO(desde, hasta, totales(ventas), anterior,
                redondear(ventas.stream().mapToDouble(Venta::envio).sum()),
                redondear(ventas.stream().mapToDouble(Venta::servicio).sum()),
                agrupado,
                serie(ventas, desde, hasta, agrupado),
                agrupar(ventas, v -> v.metodo().name()),
                agrupar(ventas, v -> v.online() ? "ONLINE" : "LOCAL"),
                categorias(filas),
                productos.stream()
                        .sorted(Comparator.comparingLong(ProductoVendido::unidades).thenComparingDouble(ProductoVendido::vendido).reversed())
                        .limit(TOPE_LISTAS).toList(),
                productos.stream().filter(p -> p.ganancia() != null)
                        .sorted(Comparator.comparingDouble(ProductoVendido::ganancia).reversed())
                        .limit(TOPE_LISTAS).toList(),
                porHora);
    }

    private static List<Punto> serie(List<Venta> ventas, LocalDate desde, LocalDate hasta, String agrupado) {
        if ("HORA".equals(agrupado)) {
            Map<Integer, List<Venta>> porHora = ventas.stream().collect(Collectors.groupingBy(v -> v.fecha().getHour()));
            List<Punto> puntos = new ArrayList<>();
            for (int h = 0; h < 24; h++) {
                puntos.add(punto(h + " h", "De " + h + " a " + (h + 1) + " h", porHora.get(h)));
            }
            return puntos;
        }

        boolean semanal = "SEMANA".equals(agrupado);
        Function<LocalDate, LocalDate> clave = d -> semanal ? d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : d;
        Map<LocalDate, List<Venta>> porFecha = ventas.stream().collect(Collectors.groupingBy(v -> clave.apply(v.fecha().toLocalDate())));
        List<Punto> puntos = new ArrayList<>();
        for (LocalDate d = clave.apply(desde); !d.isAfter(hasta); d = d.plusDays(semanal ? 7 : 1)) {
            String detalle = semanal
                    ? "Semana del " + (d.isBefore(desde) ? desde : d).format(CORTA) + " al " + (d.plusDays(6).isAfter(hasta) ? hasta : d.plusDays(6)).format(CORTA)
                    : d.format(LARGA);
            puntos.add(punto(d.format(CORTA), detalle, porFecha.get(d)));
        }
        return puntos;
    }

    private static Punto punto(String etiqueta, String detalle, List<Venta> ventas) {
        if (ventas == null) return new Punto(etiqueta, detalle, 0, 0, 0);
        return new Punto(etiqueta, detalle,
                redondear(ventas.stream().mapToDouble(Venta::total).sum()),
                redondear(ventas.stream().mapToDouble(Venta::ganancia).sum()),
                ventas.size());
    }

    private static List<Grupo> agrupar(List<Venta> ventas, Function<Venta, String> clave) {
        return ventas.stream().collect(Collectors.groupingBy(clave)).entrySet().stream()
                .map(e -> new Grupo(e.getKey(), redondear(e.getValue().stream().mapToDouble(Venta::total).sum()), e.getValue().size()))
                .sorted(Comparator.comparingDouble(Grupo::vendido).reversed())
                .toList();
    }

    private static List<Grupo> categorias(List<Object[]> filas) {
        return filas.stream().collect(Collectors.groupingBy(f -> (String) f[2])).entrySet().stream()
                .map(e -> new Grupo(e.getKey(),
                        redondear(e.getValue().stream().mapToDouble(f -> numero(f[4]).doubleValue()).sum()),
                        e.getValue().stream().mapToLong(f -> numero(f[3]).longValue()).sum()))
                .sorted(Comparator.comparingDouble(Grupo::vendido).reversed())
                .toList();
    }

    private static ProductoVendido producto(Object[] f) {
        double conCosto = numero(f[5]).doubleValue();
        Double ganancia = conCosto > 0 ? redondear(conCosto - numero(f[6]).doubleValue()) : null;
        return new ProductoVendido((Long) f[0], (String) f[1], numero(f[3]).longValue(),
                redondear(numero(f[4]).doubleValue()), ganancia, margen(ganancia, conCosto));
    }

    @Override
    public StockParadoDTO stockParado() {
        List<StockParadoDTO.Item> items = movimientoStockRepository
                .productosSinMovimientoDesde(LocalDateTime.now().minusDays(DIAS_STOCK_PARADO), negocioId()).stream()
                .map(f -> new StockParadoDTO.Item((Long) f[0], (String) f[1], numero(f[2]).intValue(),
                        redondear(numero(f[2]).doubleValue() * numero(f[3]).doubleValue()), (LocalDateTime) f[4]))
                .sorted(Comparator.comparingDouble(StockParadoDTO.Item::invertido).reversed())
                .toList();
        return new StockParadoDTO(DIAS_STOCK_PARADO, items.size(),
                redondear(items.stream().mapToDouble(StockParadoDTO.Item::invertido).sum()),
                items.stream().limit(6).toList());
    }

    @Override
    public Optional<ProductoStatDTO> historialDeProducto(Long productoId) {
        return detallePedidoRepository.historialDeProducto(productoId, negocioId());
    }

    // ---------- Base ----------

    private List<Venta> ventas(LocalDateTime inicio, LocalDateTime fin, Long negocioId) {
        Map<Long, Object[]> renglones = detallePedidoRepository.totalesPorPedido(inicio, fin, negocioId).stream()
                .collect(Collectors.toMap(f -> (Long) f[0], Function.identity()));
        Object[] vacio = {null, 0, 0, 0, 0, 0};

        return pedidoRepository.ventasCobradas(inicio, fin, negocioId).stream().map(p -> {
            Object[] r = renglones.getOrDefault((Long) p[0], vacio);
            return new Venta((LocalDateTime) p[1], numero(p[2]).doubleValue(), (MetodoPago) p[3], p[4] == null,
                    numero(p[5]).doubleValue(), numero(p[6]).doubleValue(),
                    numero(r[1]).longValue(), numero(r[2]).doubleValue(), numero(r[3]).doubleValue(),
                    numero(r[4]).doubleValue(), numero(r[5]).longValue() > 0);
        }).toList();
    }

    private static Totales totales(List<Venta> ventas) {
        double vendido = ventas.stream().mapToDouble(Venta::total).sum();
        double conCosto = ventas.stream().mapToDouble(Venta::conCosto).sum();
        double productos = ventas.stream().mapToDouble(Venta::productos).sum();
        Double ganancia = conCosto > 0 ? redondear(ventas.stream().mapToDouble(Venta::ganancia).sum()) : null;
        return new Totales(redondear(vendido), ventas.size(), ventas.stream().mapToLong(Venta::unidades).sum(),
                ventas.isEmpty() ? 0 : redondear(vendido / ventas.size()),
                ganancia, margen(ganancia, conCosto), redondear(productos - conCosto),
                ventas.stream().anyMatch(Venta::estimado));
    }

    /** Qué parte de lo vendido queda como ganancia, en %. */
    private static Double margen(Double ganancia, double vendido) {
        return ganancia == null || vendido <= 0 ? null : Math.round(ganancia / vendido * 1000) / 10.0;
    }

    private static double redondear(double n) {
        return Math.round(n * 100) / 100.0;
    }

    private static Number numero(Object o) {
        return o == null ? 0 : (Number) o;
    }

    private Long negocioId() {
        return authService.obtenerNegocioDelUsuarioActual().getId();
    }
}
