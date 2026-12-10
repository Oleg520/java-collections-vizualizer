package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.command.Element;

/** Immutable view of one stable LinkedList node and its neighboring node IDs. */
public record LinkedNode(long id, Element element, Long prevId, Long nextId) { }
