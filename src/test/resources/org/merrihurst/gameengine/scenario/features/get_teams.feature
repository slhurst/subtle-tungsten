Feature: Get teams endpoint happy path

  Scenario:
    Given a team called England with players:
      | AN Cook     | 95 | 5  |
      | AD Hales    | 70 | 10 |
      | NRD Compton | 80 | 5  |
      | JE Root     | 95 | 40 |
      | JWA Taylor  | 85 | 5  |
      | BA Stokes   | 85 | 70 |
      | JM Bairstow | 85 | 2  |
      | MM Ali      | 75 | 60 |
      | CR Woakes   | 60 | 70 |
      | SCJ Broad   | 45 | 90 |
      | ST Finn     | 10 | 85 |
    And a team called England2 with players:
      | AN Cook     | 95 | 5  |
      | AD Hales    | 70 | 10 |
      | T Westley   | 80 | 5  |
      | JE Root     | 95 | 40 |
      | JWA Taylor  | 85 | 5  |
      | BA Stokes   | 85 | 70 |
      | JM Bairstow | 85 | 2  |
      | MM Ali      | 75 | 60 |
      | CR Woakes   | 60 | 70 |
      | SCJ Broad   | 45 | 90 |
      | ST Finn     | 10 | 85 |
    And the server is started
    When get teams is called
    Then team response is 200
    And 2 teams are returned
    And there is a team called England
    And there is a team called England2