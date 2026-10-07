package com.localagent.adapter.config;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.NameMatchTransactionAttributeSource;
import org.springframework.transaction.interceptor.RuleBasedTransactionAttribute;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/**
 * Pone la frontera transaccional en el límite de la capa de aplicación sin anotar los casos de uso: así
 * {@code application} sigue libre de Spring (lo exige ArchitectureRulesTest) y cada operación corre en UNA transacción.
 *
 * <p>Sin esto, cada {@code findById} y el {@code save} de un caso de uso eran transacciones separadas, y las lecturas
 * posteriores al guardado (para armar la respuesta) quedaban fuera de la que escribió. No se debe aplicar a
 * {@code AskAgentUseCase}: la llamada al modelo dura segundos o minutos y mantendría una conexión ocupada.
 */
final class TransactionalUseCases {

    private TransactionalUseCases() {
    }

    /** Operación que escribe: una transacción de lectura y escritura por llamada; revierte ante cualquier excepción. */
    static <T> T readWrite(Class<T> type, T target, PlatformTransactionManager tm) {
        return wrap(type, target, tm, false);
    }

    /** Operación de solo lectura: varias consultas ven un estado coherente y se indica al proveedor que no escribirá. */
    static <T> T readOnly(Class<T> type, T target, PlatformTransactionManager tm) {
        return wrap(type, target, tm, true);
    }

    private static <T> T wrap(Class<T> type, T target, PlatformTransactionManager tm, boolean readOnly) {
        RuleBasedTransactionAttribute attribute = new RuleBasedTransactionAttribute();
        attribute.setReadOnly(readOnly);
        NameMatchTransactionAttributeSource attributes = new NameMatchTransactionAttributeSource();
        attributes.addTransactionalMethod("*", attribute);

        ProxyFactory factory = new ProxyFactory(target);
        factory.setInterfaces(type);
        factory.addAdvice(new TransactionInterceptor(tm, attributes));
        return type.cast(factory.getProxy());
    }
}
