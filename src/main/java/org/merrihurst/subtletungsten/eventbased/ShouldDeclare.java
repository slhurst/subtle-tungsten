package org.merrihurst.subtletungsten.eventbased;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.function.Function;

public interface ShouldDeclare extends Function<ImmutableList<Over>, Boolean> {
}
