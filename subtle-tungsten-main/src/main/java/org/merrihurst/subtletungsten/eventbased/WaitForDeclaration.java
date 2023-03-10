package org.merrihurst.subtletungsten.eventbased;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

@Component
public class WaitForDeclaration implements ShouldDeclare { //TODO: work out how to do this properly

    @Override
    public Boolean apply(ImmutableList<Over> overs) {
        return false;
    }
}
