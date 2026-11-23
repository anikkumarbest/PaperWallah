package com.paperwallah.model;
public record PaperVersionInfo(int id, int paperId, int versionNo, String createdAt, String summary, double totalMarks, int questions) {}
