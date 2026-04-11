package services

import (
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"strings"

	"sdui-bff/internal/models"
)

// stablePicsumSeed returns a short hex seed so URLs stay deterministic per id + role.
func stablePicsumSeed(id, role string) string {
	h := sha256.Sum256([]byte(id + "|" + role))
	return hex.EncodeToString(h[:12])
}

// PicsumThumbnail is a portrait still (2:3 style) for cards.
func PicsumThumbnail(id string) string {
	return fmt.Sprintf("https://picsum.photos/seed/%s/400/600", stablePicsumSeed(id, "thumb"))
}

// PicsumBackdrop is a wide hero/backdrop image.
func PicsumBackdrop(id string) string {
	return fmt.Sprintf("https://picsum.photos/seed/%s/1280/720", stablePicsumSeed(id, "backdrop"))
}

// AvatarURL is a real face avatar from pravatar (HTTPS).
func AvatarURL(userID string) string {
	// Deterministic "face" per user without storing files.
	return fmt.Sprintf("https://i.pravatar.cc/300?u=%s", strings.ReplaceAll(userID, " ", "+"))
}

// buildCatalog generates a large deterministic catalog for demos and SDUI stress tests.
func buildCatalog(n int) []models.ContentItem {
	titles := []string{
		"Dune: Part Three", "Severance S3", "The Penguin S2", "Oppenheimer II", "Ripley S2",
		"The Bear S4", "Shogun S2", "Slow Horses S5", "Succession S5", "Andor S2",
		"Foundation S3", "Silo S2", "Dark Matter", "3 Body Problem S2", "The Last of Us S2",
		"House of the Dragon S3", "The White Lotus S4", "True Detective: Night Country",
		"Fallout", "Arcane S2", "Blue Eye Samurai S2", "Invincible S3", "The Boys S5",
		"Reacher S3", "Mr. & Mrs. Smith", "Presumed Innocent", "The Gentlemen",
		"Bridgerton S4", "Emily in Paris S5", "Wednesday S2", "Stranger Things S5",
		"The Witcher S4", "Squid Game S2", "All of Us Are Dead S2", "Kingdom: Ashin",
		"Cyberpunk: Edgerunners S2", "Castlevania: Nocturne S2", "Scott Pilgrim",
		"Spider-Verse Beyond", "Across the Spider-Verse II", "Everything Everywhere II",
		"Poor Things Returns", "Barbie World", "Oppenheimer: Trinity", "Nolan Untitled",
		"Blade Runner 2099", "Alien: Romulus II", "Predator: Badlands", "Prey II",
		"Mission: Impossible 9", "John Wick: Chapter 5", "Atomic Blonde Returns",
		"The Matrix Resurgence", "Avatar: Fire and Ash", "Gladiator III",
		"Knives Out: Wakefield", "Glass Onion Again", "Bullet Train 2",
		"Extraction 3", "Red Notice 2", "6 Underground 2", "Bright 2",
		"The Gray Man Returns", "Heart of Stone II", "Rebel Moon: Part Three",
		"Army of the Dead: Lost Vegas", "Bird Box Barcelona II", "Old Guard II",
		"Enola Holmes 3", "Millie Bobby Brown Heist", "Nimona Returns",
		"Spider-Man: Beyond Brand", "Doctor Strange: Multiverse III",
		"Black Panther: Wakanda Rising", "Thor: Legend", "Captain America: Brave Old World",
		"Deadpool & Wolverine Again", "Fantastic Four: First Steps II",
		"Thunderbolts Strike", "Blade: Nightstalkers", "Moon Knight S2",
		"Loki S3", "What If S3", "Echo S2", "Ironheart S2", "Agatha: Coven War",
		"Daredevil: Born Again S2", "Spider-Man: Freshman Year S2", "X-Men '98 S2",
	}

	genres := [][]string{
		{"sci-fi", "drama"}, {"thriller", "mystery"}, {"crime", "drama"},
		{"comedy", "romance"}, {"horror", "thriller"}, {"action", "adventure"},
		{"animation", "fantasy"}, {"documentary", "history"}, {"war", "drama"},
	}

	types := []string{"movie", "series", "short"}
	ratings := []string{"TV-MA", "TV-14", "PG-13", "R", "TV-Y7"}

	out := make([]models.ContentItem, n)
	for i := 0; i < n; i++ {
		t := titles[i%len(titles)]
		id := fmt.Sprintf("content_%04d", i+1)
		g := genres[i%len(genres)]
		out[i] = models.ContentItem{
			ID:           id,
			Title:        fmt.Sprintf("%s (%d)", t, i+1),
			Description:  longDescription(t, i),
			ThumbnailURL: PicsumThumbnail(id),
			BackdropURL:  PicsumBackdrop(id),
			Year:         2018 + (i % 8),
			DurationMins: 45 + (i % 120),
			Rating:       ratings[i%len(ratings)],
			Genres:       g,
			ContentType:  types[i%len(types)],
			MatchScore:   98 - (i % 40),
		}
	}
	return out
}

func longDescription(title string, seed int) string {
	return fmt.Sprintf(
		"%s — In this sweeping entry, characters face impossible choices as "+
			"loyalties fracture and secrets surface. Episode arcs weave together "+
			"storylines across %d locations with a cast of unforgettable performances. "+
			"Cinematography and score elevate every beat of the journey.",
		title, 3+(seed%12),
	)
}
