package com.nacionservicios.emv.eventsourcing;

/**
 * Liga el nombre persistido de un evento con su clase. Se declara un bean por evento. El nombre lleva version
 * ({@code order.placed.v1}) y no cambia aunque la clase se renombre.
 */
public record EventType<T>(String name, Class<T> type) {
}
