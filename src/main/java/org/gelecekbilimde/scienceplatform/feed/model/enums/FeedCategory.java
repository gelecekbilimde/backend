package org.gelecekbilimde.scienceplatform.feed.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * Akış konuları. Kaynakların kendi kategorileri birbirinden farklı olduğu için
 * içerikler başlık/kategori metnindeki anahtar kelimelerle bu konulara ayrılır
 * (bkz. FeedCategorizer). Anahtar kelimeler küçük harf, Türkçe + İngilizcedir ve
 * kelime başında eşleşir ("astronom" → "astronomy", "anatomi" içindeki "atom" eşleşmez).
 */
@Getter
@RequiredArgsConstructor
public enum FeedCategory {

	SPACE("Uzay ve Astronomi", List.of(
		"uzay", "astronom", "gezegen", "galaksi", "yıldız", "kara delik", "karadelik", "mars", "güneş sistemi",
		"teleskop", "nasa", "roket", "uydu", "kozmik", "evren",
		"space", "astronom", "planet", "galaxy", "black hole", "telescope", "rocket", "satellite", "cosmic",
		"universe", "asteroid", "comet", "exoplanet", "moon", "lunar", "orbit"
	)),
	PHYSICS("Fizik", List.of(
		"fizik", "kuantum", "parçacık", "atom", "görelilik",
		"physics", "quantum", "particle", "photon", "relativity", "laser", "superconduct", "neutrino"
	)),
	BIOLOGY("Biyoloji ve Evrim", List.of(
		"biyoloji", "evrim", "genetik", "dna", "hücre", "hayvan", "bitki", "fosil", "ekoloji",
		"biology", "evolution", "genetic", "gene", "cell", "species", "animal", "plant", "fossil", "ecolog",
		"bacteria", "microb", "dinosaur"
	)),
	HEALTH("Sağlık ve Tıp", List.of(
		"sağlık", "tıp", "hastalık", "kanser", "aşı", "virüs", "ilaç", "tedavi", "beslenme",
		"health", "medic", "disease", "cancer", "vaccine", "virus", "drug", "therapy", "patient", "clinical",
		"alzheimer", "diabetes", "infection"
	)),
	BRAIN("Psikoloji ve Nörobilim", List.of(
		"psikoloji", "beyin", "nöro", "zihin", "davranış", "bilinç",
		"psycholog", "brain", "neuro", "mind", "behavio", "conscious", "memory", "sleep"
	)),
	EARTH("Yer Bilimleri ve İklim", List.of(
		"iklim", "deprem", "volkan", "okyanus", "atmosfer", "jeoloji", "küresel ısınma", "çevre",
		"climate", "earthquake", "volcano", "ocean", "atmospher", "geolog", "warming", "environment", "glacier",
		"carbon", "weather"
	)),
	CHEMISTRY("Kimya", List.of(
		"kimya", "molekül", "element", "reaksiyon",
		"chemistry", "chemical", "molecule", "catalyst", "reaction"
	)),
	TECHNOLOGY("Teknoloji ve Yapay Zekâ", List.of(
		"teknoloji", "yapay zeka", "yapay zekâ", "robot", "bilgisayar", "yazılım", "algoritma",
		"technology", "artificial intelligence", "robot", "computer", "software", "algorithm",
		"machine learning", "battery", "semiconductor", "chip"
	)),
	MATHEMATICS("Matematik", List.of(
		"matematik", "teorem", "geometri",
		"mathemat", "theorem", "geometry", "equation", "topology"
	)),
	GENERAL("Genel Bilim", List.of());

	private final String label;
	private final List<String> keywords;

}
