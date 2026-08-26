package com.cmhh.haloomnimotive.pack.model;

// Metadata parsed from a content pack's `info` file (see docs/architecture.md §4).
public record PackInfo(String name, String version, String author, String description) {
}
