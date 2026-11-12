package com.claimflow.claim;

/// Which claims a list shows.
public enum ListScope {
    // The signed-in user's own claims, drafts included
    MINE,
    // Every submitted claim (claims team and report readers only); other people's drafts are never shown
    ALL
}
