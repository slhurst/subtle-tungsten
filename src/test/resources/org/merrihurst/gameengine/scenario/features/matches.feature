Feature: Matches and stuff
  Scenario: A match is started
    Given standard teams are setup
    And the server is started
    And a client is registered
    When match for player team with ID 1 and opposition team with ID 2 is started
    Then response is 200
    And the new match ID is posted to the standard client

  Scenario: An innings is started
    Given a match is started
    When an innings is started for the match created with batting team 1 and bowling team 2
    Then response is 200