package vn.sgunotice.dto;

/** Public user feedback submission payload; 'website' is an anti-bot honeypot field. */
public record FeedbackSubmission(String category, String message, String contact, String website) {}
