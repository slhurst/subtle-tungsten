package org.merrihurst.subtletungsten.web.controller;

/**
 * Every career page, rendered for a manager of a women's side: Kent Women, whose squad, market, fixtures and tables are
 * the women's game's, and whose club's business is Kent's.
 */
class WomensCareerPagesRenderTest extends CareerPagesRenderTest {

    @Override
    String club() {
        return "10018";
    }
}
