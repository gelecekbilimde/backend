package org.gelecekbilimde.scienceplatform.feed.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * Akış konuları. Kaynakların kendi kategorileri birbirinden farklı olduğu için
 * içerikler başlık/kategori metnindeki anahtar kelimelerle bu konulara ayrılır
 * (bkz. FeedCategorizer). Anahtar kelimeler küçük harf, Türkçe + İngilizcedir ve
 * kelime başında eşleşir ("astronom" → "astronomy", "anatomi" içindeki "atom" eşleşmez);
 * 3 harf ve daha kısa olanlar tam kelime olarak eşleşir ("ai" "air" ile, "aşı" "aşırı" ile eşleşmez).
 * Android (RssCategory) ve iOS (RssCategory) ile aynı tutulur.
 */
@Getter
@RequiredArgsConstructor
public enum FeedCategory {

	SPACE("Uzay ve Astronomi", List.of(
		"uzay", "astronom", "gezegen", "galaksi", "yıldız", "kara delik", "karadelik", "mars", "güneş sistemi",
		"teleskop", "nasa", "roket", "uydu", "kozmik", "evren", "astronot", "ay yüzeyi", "kuyruklu yıldız",
		"space", "planet", "galax", "black hole", "telescope", "rocket", "satellite", "cosmic", "cosmolog",
		"universe", "asteroid", "comet", "exoplanet", "moon", "lunar", "orbit", "stellar", "supernova",
		"nebula", "astronaut", "spacecraft", "jwst", "webb", "esa"
	)),
	PHYSICS("Fizik", List.of(
		"fizik", "kuantum", "parçacık", "atom", "görelilik",
		"physics", "physicist", "quantum", "particle", "photon", "relativity", "laser", "superconduct", "neutrino",
		"electron", "magnet", "plasma", "fusion", "dark matter", "gravit", "higgs", "collider", "cern"
	)),
	BIOLOGY("Biyoloji ve Evrim", List.of(
		"biyoloji", "evrim", "genetik", "dna", "hücre", "hayvan", "bitki", "fosil", "ekoloji",
		"biolog", "evolution", "evolv", "genetic", "genom", "gene", "cell", "species", "animal", "plant",
		"fossil", "ecolog", "bacteri", "microb", "dinosaur", "protein", "enzyme", "embryo", "organoid",
		"stem cell", "insect", "bird", "fish", "mammal", "primate", "fungi", "fungus", "tree", "forest"
	)),
	HEALTH("Sağlık ve Tıp", List.of(
		"sağlık", "tıp", "hastalık", "kanser", "aşı", "virüs", "ilaç", "tedavi", "beslenme",
		"health", "medic", "disease", "cancer", "vaccine", "virus", "drug", "therapy", "patient", "clinical",
		"alzheimer", "diabetes", "infection", "obesity", "heart", "immun", "antibiot", "pandemic", "covid",
		"hospital", "surgery", "mortality", "tumor", "tumour"
	)),
	BRAIN("Psikoloji ve Nörobilim", List.of(
		"psikoloji", "beyin", "nöro", "zihin", "davranış", "bilinç",
		"psycholog", "brain", "neuro", "mind", "behavio", "conscious", "memory", "sleep", "cognit",
		"forebrain", "cortex", "mental", "emotion", "autism", "depression"
	)),
	EARTH("Yer Bilimleri ve İklim", List.of(
		"iklim", "deprem", "volkan", "okyanus", "atmosfer", "jeoloji", "küresel ısınma", "çevre",
		"climate", "earthquake", "volcan", "ocean", "atmospher", "geolog", "warming", "environment", "glacier",
		"carbon", "weather", "fisher", "sustainab", "pollution", "drought", "flood", "wildfire", "sea level",
		"biodiversity", "emission"
	)),
	CHEMISTRY("Kimya", List.of(
		"kimya", "molekül", "element", "reaksiyon",
		"chemistry", "chemist", "chemical", "molecul", "catalys", "reaction", "polymer", "compound", "crystal"
	)),
	TECHNOLOGY("Teknoloji ve Yapay Zekâ", List.of(
		"teknoloji", "yapay zeka", "yapay zekâ", "robot", "bilgisayar", "yazılım", "algoritma",
		"technology", "artificial intelligence", "computer", "software", "algorithm",
		"machine learning", "battery", "semiconductor", "chip", "ai", "neural network",
		"language model", "llm", "quantum comput", "engineer", "drone", "solar panel"
	)),
	MATHEMATICS("Matematik", List.of(
		"matematik", "teorem", "geometri",
		"mathemat", "theorem", "geometry", "equation", "topolog", "prime number", "proof", "conjecture",
		"statistic"
	)),
	GENERAL("Genel Bilim", List.of());

	private final String label;
	private final List<String> keywords;

}
