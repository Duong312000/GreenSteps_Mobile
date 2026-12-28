package com.greensteps.mobile.util;

import java.util.*;

/** Immutable defensive list copy with List.copyOf null rejection, available on API 24. */
public final class CompatCollections {
    private CompatCollections() {}
    public static <T> List<T> immutableList(Collection<? extends T> source){
        Objects.requireNonNull(source);List<T> copy=new ArrayList<>(source.size());
        for(T item:source)copy.add(Objects.requireNonNull(item));
        return Collections.unmodifiableList(copy);
    }
}