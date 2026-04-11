// Package unsplash holds demo image URLs for development and mocks.
// Images are served from images.unsplash.com (see Unsplash license for attribution in production).
package unsplash

// Avatar is a generic portrait suitable for mock profile pictures.
const Avatar = "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=256&h=256&fit=crop&q=80&auto=format"

// LogoRaster is a small brand/cinema-style mark (PNG/JPEG via Unsplash CDN; not SVG).
const LogoRaster = "https://images.unsplash.com/photo-1611162617218-29a5be9aac64?w=128&h=128&fit=crop&q=80&auto=format"

var poster = []string{
	"https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1478720568477-152d9b164e26?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1440404653325-ab127d49abc1?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1574267432553-4a46258135fc?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1524985069026-dd778a71c31b?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1509281373149-e952c21b21ff?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1485846234645-a62644f84728?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1598899134739-24d2463b7b23?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1594909122849-11baa2f7c7f3?w=500&q=80&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1626814026160-2237a95fc5a0?w=500&q=80&auto=format&fit=crop",
}

var backdrop = []string{
	"https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?w=1400&q=85&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1517604931442-7e0c8ed2963c?w=1400&q=85&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1485846234645-a62644f84728?w=1400&q=85&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=1400&q=85&auto=format&fit=crop",
	"https://images.unsplash.com/photo-1574267432553-4a46258135fc?w=1400&q=85&auto=format&fit=crop",
}

// Poster returns a stable poster-style URL for index i (movie grid, carousels).
func Poster(i int) string { return poster[i%len(poster)] }

// Backdrop returns a wide backdrop URL for index i (heroes, detail headers).
func Backdrop(i int) string { return backdrop[i%len(backdrop)] }
