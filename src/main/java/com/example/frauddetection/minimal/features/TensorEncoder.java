package com.example.frauddetection.minimal.features;

import deepnetts.tensor.TensorBase;

/**
 * Turns a business record into the tensor that a Deep Netts network reads.
 *
 * @param <R> the business record, for example a transaction
 * @param <T> the Deep Netts tensor type that the network reads
 */
@FunctionalInterface
public interface TensorEncoder<R, T extends TensorBase> {

    /**
     * Encodes one record as network inputs.
     */
    T encodeToTensor(R record);
}