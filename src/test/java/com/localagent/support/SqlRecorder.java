package com.localagent.support;

import org.hibernate.resource.jdbc.spi.StatementInspector;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Registra el SQL que Hibernate envía a la base, para comprobar QUÉ sentencias se ejecutan y no solo cuántas. */
public class SqlRecorder implements StatementInspector {

    public static final List<String> STATEMENTS = new CopyOnWriteArrayList<>();

    @Override
    public String inspect(String sql) {
        STATEMENTS.add(sql.toLowerCase().strip());
        return sql;
    }
}
