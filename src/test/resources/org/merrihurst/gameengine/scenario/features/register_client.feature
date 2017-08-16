Feature: Register client happy path

  Scenario: It all works
    Given the server is started
    When a client with endpoint localhost:7654 is registered
    Then team response is 200
    And a client UUID is returned