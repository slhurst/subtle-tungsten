/**
 * The League's money: crowds, ledgers, sponsorship and the stadium. Everything here is pure. State is held in immutable
 * records that Jackson can serialise, anything random draws from a generator the caller passes in, and money is in
 * whole pounds. Weeks are numbered from 1 to {@link org.merrihurst.subtletungsten.league.finance.Ledger#WEEKS}, the
 * season's own weeks first and the off-season after them.
 */
package org.merrihurst.subtletungsten.league.finance;
