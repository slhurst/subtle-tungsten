package org.merrihurst.subtletungsten.eventbased;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.subtletungsten.eventbased.event.DeclareEvent;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

@Component
public class WaitForDeclaration implements ShouldDeclare { //TODO: work out how to do this properly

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
