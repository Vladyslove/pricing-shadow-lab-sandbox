Feature: Price calculation REST and GraphQL contracts

  Background:
    * url baseUrl

  Scenario: REST returns money as amount and currency
    Given path 'api', 'price-calculations', calculationId
    When method get
    Then status 200
    And match response.base == { amount: '19.00', currency: 'EUR' }
    And match response.finalTotal == { amount: '19.00', currency: 'EUR' }
    And match response.ruleVersion == 'pricing-v1'

  Scenario: DGS GraphQL returns the same money shape
    * def query =
      """
      query($id: ID!) {
        priceCalculation(id: $id) {
          orderId
          base { amount currency }
          finalTotal { amount currency }
          ruleVersion
        }
      }
      """
    * def payload = { query: '#(query)', variables: { id: '#(calculationId)' } }
    Given path 'graphql'
    And request payload
    When method post
    Then status 200
    And match response.errors == '#notpresent'
    And match response.data.priceCalculation.orderId == 'karate-order'
    And match response.data.priceCalculation.base == { amount: '19.00', currency: 'EUR' }
    And match response.data.priceCalculation.finalTotal == { amount: '19.00', currency: 'EUR' }
    And match response.data.priceCalculation.ruleVersion == 'pricing-v1'
