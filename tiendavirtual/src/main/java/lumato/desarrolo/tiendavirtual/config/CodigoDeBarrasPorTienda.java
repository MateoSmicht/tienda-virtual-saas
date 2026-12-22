package lumato.desarrolo.tiendavirtual.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Al arrancar: saca el índice viejo que hacía único el código de barras en toda la plataforma.
// Hibernate (ddl-auto=update) crea el nuevo, por tienda, pero no borra los que ya no se usan.
// Si el índice viejo no está, no hace nada.
@Component
public class CodigoDeBarrasPorTienda implements ApplicationRunner {

    @Autowired
    private DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) throws SQLException {
        try (Connection conexion = dataSource.getConnection()) {
            if (!"MySQL".equalsIgnoreCase(conexion.getMetaData().getDatabaseProductName())) return;

            Map<String, List<String>> columnasPorIndice = new HashMap<>();
            try (ResultSet rs = conexion.getMetaData().getIndexInfo(conexion.getCatalog(), null, "productos", true, false)) {
                while (rs.next()) {
                    if (rs.getString("INDEX_NAME") == null) continue;
                    columnasPorIndice.computeIfAbsent(rs.getString("INDEX_NAME"), k -> new ArrayList<>())
                            .add(rs.getString("COLUMN_NAME").toLowerCase());
                }
            }
            for (Map.Entry<String, List<String>> indice : columnasPorIndice.entrySet()) {
                if (!indice.getValue().equals(List.of("codigo_barra"))) continue;
                try (Statement st = conexion.createStatement()) {
                    st.executeUpdate("ALTER TABLE productos DROP INDEX `" + indice.getKey() + "`");
                }
                System.out.println("Productos: el código de barras ahora es único por tienda (se quitó el índice " + indice.getKey() + ").");
            }
        }
    }
}
