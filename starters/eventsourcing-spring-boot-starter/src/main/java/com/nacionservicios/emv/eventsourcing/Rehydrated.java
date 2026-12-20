package com.nacionservicios.emv.eventsourcing;

/** Estado reconstruido y la version del stream con la que se debe volver a escribir (0 = stream vacio). */
public record Rehydrated<S>(S state, long version) {
}
