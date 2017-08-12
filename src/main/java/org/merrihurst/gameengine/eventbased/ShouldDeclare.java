package org.merrihurst.gameengine.eventbased;

import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.function.Function;

public interface ShouldDeclare extends Function<ImmutableList<Over>, Boolean> {
}
