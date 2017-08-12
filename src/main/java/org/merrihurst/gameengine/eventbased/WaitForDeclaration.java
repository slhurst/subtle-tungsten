package org.merrihurst.gameengine.eventbased;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.gameengine.eventbased.event.DeclareEvent;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.function.Function;

public class WaitForDeclaration implements ShouldDeclare {

    private boolean declare = false;

    @Override
    public Boolean apply(ImmutableList<Over> overs) {
        return declare;
    }

    @Subscribe
    public void handle(DeclareEvent event) {
        declare = true;
    }
}
