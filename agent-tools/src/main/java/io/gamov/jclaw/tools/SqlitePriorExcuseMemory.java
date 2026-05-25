package io.gamov.jclaw.tools;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads prior declines from the shared {@code mocks/memory.sqlite} (demo-spec §6),
 * pre-seeded by {@link MemorySeeder}. Backs {@code ReadTools.searchPriorExcuses()}.
 */
public final class SqlitePriorExcuseMemory implements PriorExcuseMemory {

    private final String url;

    public SqlitePriorExcuseMemory(Path sqliteFile) {
        this.url = "jdbc:sqlite:" + sqliteFile.toAbsolutePath();
    }

    @Override
    public List<String> searchPriorExcuses() {
        List<String> out = new ArrayList<>();
        try (Connection c = DriverManager.getConnection(url);
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT summary FROM prior_excuses ORDER BY id DESC")) {
            while (rs.next()) {
                out.add(rs.getString("summary"));
            }
        } catch (Exception e) {
            // Missing table/file behaves like no memory — never crash the demo over memory.
            return List.of();
        }
        return out;
    }
}
