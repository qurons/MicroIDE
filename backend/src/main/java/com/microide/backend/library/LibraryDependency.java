package com.microide.backend.library;

/** One direct dependency declared by a library release (MI-130 / MI-131). */
public record LibraryDependency(String libraryId, String constraint) {
}
