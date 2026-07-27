// A service ticket opened on the service desk for the failures detected in a region.
package io.temporal.prototype.fleet.models;

public record ServiceTicket(String ticketId, String summary) {
}
