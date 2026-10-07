package com.localagent.adapter.config;

import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.dto.RestockTargetCommand;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.domain.exception.InvalidQuantityException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La frontera transaccional de los casos de uso (hallazgo de la auditoría): una transacción por llamada, que revierte
 * ante un error y marca las lecturas como solo lectura.
 */
class TransactionalUseCasesTest {

    private final PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
    private final TransactionStatus status = mock(TransactionStatus.class);
    private final ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);

    private static final RestockOrderResult ORDER = new RestockOrderResult(1L, "CREATED", LocalDateTime.now(), List.of());

    private CreateRestockOrderUseCase target(boolean fails) {
        return new CreateRestockOrderUseCase() {
            public RestockOrderResult create(List<RestockItemCommand> items) {
                if (fails) throw new InvalidQuantityException("cantidad inválida");
                return ORDER;
            }
            public RestockOrderResult createToTarget(List<RestockTargetCommand> targets) { return create(List.of()); }
        };
    }

    @Test
    void cadaLlamadaCorreEnUnaTransaccionQueSeConfirma() {
        when(tm.getTransaction(any())).thenReturn(status);
        CreateRestockOrderUseCase useCase = TransactionalUseCases.readWrite(CreateRestockOrderUseCase.class, target(false), tm);

        assertEquals(ORDER, useCase.create(List.of()));

        verify(tm, times(1)).getTransaction(definition.capture());
        verify(tm, times(1)).commit(status);
        verify(tm, never()).rollback(any());
        assertFalse(definition.getValue().isReadOnly());
    }

    @Test
    void unaReglaDeNegocioIncumplidaRevierteLaTransaccion() {
        when(tm.getTransaction(any())).thenReturn(status);
        CreateRestockOrderUseCase useCase = TransactionalUseCases.readWrite(CreateRestockOrderUseCase.class, target(true), tm);

        assertThrows(InvalidQuantityException.class, () -> useCase.create(List.of()));

        verify(tm).rollback(status);
        verify(tm, never()).commit(any());
    }

    @Test
    void lasLecturasSeMarcanComoSoloLectura() {
        when(tm.getTransaction(any())).thenReturn(status);
        CreateRestockOrderUseCase reader = TransactionalUseCases.readOnly(CreateRestockOrderUseCase.class, target(false), tm);

        reader.createToTarget(List.of());

        verify(tm).getTransaction(definition.capture());
        assertTrue(definition.getValue().isReadOnly());
    }

    @Test
    void elProxyExponeLaMismaInterfazYNoCambiaElResultado() {
        when(tm.getTransaction(any())).thenReturn(status);
        CreateRestockOrderUseCase proxy = TransactionalUseCases.readWrite(CreateRestockOrderUseCase.class, target(false), tm);

        assertTrue(proxy instanceof CreateRestockOrderUseCase);
        assertEquals(ORDER, proxy.createToTarget(List.of()));
    }
}
