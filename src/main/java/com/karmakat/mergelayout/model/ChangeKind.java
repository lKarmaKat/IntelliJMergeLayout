package com.karmakat.mergelayout.model;

/** How a zone is drawn: the four kinds of the IDE's diff colour scheme (blue modified, green added, grey removed, red conflict). */
public enum ChangeKind {
    INSERTED, DELETED, MODIFIED, CONFLICT
}
