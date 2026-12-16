//! Layout engine for the "circle" screen.
//!
//! Kotlin hands over the people returned by `GET users/me/circle` together with the size of the
//! canvas, and gets back where to draw every person and the three clouds they live in. The
//! layout is deterministic for a given seed (the user id), so the picture does not reshuffle
//! each time the screen opens.

uniffi::setup_scaffolding!();

use std::f32::consts::PI;

/// Golden angle in radians: spreads points evenly on a disc (phyllotaxis).
const GOLDEN_ANGLE: f32 = 2.399_963_2;

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum Cloud {
    /// People the user talks with privately.
    Close,
    /// People met at the same events (n+1).
    Events,
    /// Members of the user's neighborhood group (n+2).
    Groups,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Person {
    pub id: i64,
    pub cloud: Cloud,
}

/// A person with the position and size at which to draw them. Units are those of the canvas.
#[derive(Debug, Clone, uniffi::Record)]
pub struct PlacedPerson {
    pub id: i64,
    pub cloud: Cloud,
    pub x: f32,
    pub y: f32,
    pub radius: f32,
    /// 0..1, to desynchronize the floating animation of each person.
    pub phase: f32,
}

/// The ellipse of one cloud.
#[derive(Debug, Clone, uniffi::Record)]
pub struct CloudShape {
    pub cloud: Cloud,
    pub cx: f32,
    pub cy: f32,
    pub rx: f32,
    pub ry: f32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CircleLayout {
    /// Outermost cloud first, so that drawing them in order stacks them correctly.
    pub clouds: Vec<CloudShape>,
    pub people: Vec<PlacedPerson>,
}

/// Small deterministic generator (xorshift64*): same seed, same picture, on every device.
struct Rng(u64);

impl Rng {
    fn new(seed: u64) -> Self {
        Rng(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1)
    }

    fn next_f32(&mut self) -> f32 {
        self.0 ^= self.0 >> 12;
        self.0 ^= self.0 << 25;
        self.0 ^= self.0 >> 27;
        let v = self.0.wrapping_mul(0x2545_F491_4F6C_DD1D);
        ((v >> 40) as f32) / ((1u64 << 24) as f32)
    }
}

/// Fraction of the half-size of the canvas covered by each cloud: (inner, outer).
/// Close people sit in the heart, event people around them, group people on the outside.
fn band(cloud: Cloud) -> (f32, f32) {
    match cloud {
        Cloud::Close => (0.0, 0.30),
        Cloud::Events => (0.36, 0.62),
        Cloud::Groups => (0.68, 0.94),
    }
}

fn cloud_order() -> [Cloud; 3] {
    [Cloud::Groups, Cloud::Events, Cloud::Close]
}

/// Computes where to draw everybody on a `width` x `height` canvas.
#[uniffi::export]
pub fn compute_layout(people: Vec<Person>, width: f32, height: f32, seed: u64) -> CircleLayout {
    let (cx, cy) = (width / 2.0, height / 2.0);
    let (hw, hh) = (width / 2.0, height / 2.0);

    let clouds = cloud_order()
        .iter()
        .map(|&cloud| {
            let (_, outer) = band(cloud);
            CloudShape { cloud, cx, cy, rx: hw * outer + 0.04 * hw, ry: hh * outer + 0.04 * hh }
        })
        .collect();

    let mut rng = Rng::new(seed);
    let mut placed: Vec<PlacedPerson> = Vec::with_capacity(people.len());

    for cloud in cloud_order().iter().rev() {
        let members: Vec<&Person> = people.iter().filter(|p| p.cloud == *cloud).collect();
        let n = members.len();
        if n == 0 {
            continue;
        }
        let (inner, outer) = band(*cloud);
        let radius = node_radius(*cloud, n, (inner, outer), hw, hh);
        let angle_offset = rng.next_f32() * 2.0 * PI;

        for (i, person) in members.iter().enumerate() {
            // Equal-area spiral inside the band, slightly shaken so it does not look like a machine.
            let t = (i as f32 + 0.5) / n as f32;
            let r = (inner * inner + t * (outer * outer - inner * inner)).sqrt();
            let a = angle_offset + i as f32 * GOLDEN_ANGLE;
            let jitter = (rng.next_f32() - 0.5) * 0.04;
            let r = (r + jitter).clamp(inner, outer);
            placed.push(PlacedPerson {
                id: person.id,
                cloud: *cloud,
                x: cx + a.cos() * r * hw,
                y: cy + a.sin() * r * hh,
                radius,
                phase: rng.next_f32(),
            });
        }
    }

    relax(&mut placed, width, height);
    CircleLayout { clouds, people: placed }
}

/// Biggest radius at which `n` people still fit in their band, capped so a lonely person stays
/// reasonably sized and floored so a crowd stays readable.
fn node_radius(cloud: Cloud, n: usize, (inner, outer): (f32, f32), hw: f32, hh: f32) -> f32 {
    let band_area = PI * (outer * outer - inner * inner) * hw * hh;
    let fit = (band_area * 0.35 / (n as f32 * PI)).sqrt();
    let (min, max) = match cloud {
        Cloud::Close => (14.0, 30.0),
        Cloud::Events => (10.0, 22.0),
        Cloud::Groups => (7.0, 16.0),
    };
    fit.clamp(min, max).min(hw.min(hh) * 0.2)
}

/// A few passes pushing overlapping people apart, then keeping everybody inside the canvas.
fn relax(people: &mut [PlacedPerson], width: f32, height: f32) {
    for _ in 0..24 {
        for i in 0..people.len() {
            for j in (i + 1)..people.len() {
                let (dx, dy) = (people[j].x - people[i].x, people[j].y - people[i].y);
                let min = (people[i].radius + people[j].radius) * 1.08;
                let d2 = dx * dx + dy * dy;
                if d2 >= min * min {
                    continue;
                }
                let d = d2.sqrt();
                // Exactly superposed: separate along a direction derived from the indexes.
                let (ux, uy) = if d > 1e-3 {
                    (dx / d, dy / d)
                } else {
                    let a = (i * 7 + j) as f32;
                    (a.cos(), a.sin())
                };
                let push = (min - d) / 2.0;
                people[i].x -= ux * push;
                people[i].y -= uy * push;
                people[j].x += ux * push;
                people[j].y += uy * push;
            }
        }
        for p in people.iter_mut() {
            p.x = p.x.clamp(p.radius, (width - p.radius).max(p.radius));
            p.y = p.y.clamp(p.radius, (height - p.radius).max(p.radius));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn crowd(close: i64, events: i64, groups: i64) -> Vec<Person> {
        let mut v = Vec::new();
        let mut id = 0;
        for (n, cloud) in [(close, Cloud::Close), (events, Cloud::Events), (groups, Cloud::Groups)] {
            for _ in 0..n {
                id += 1;
                v.push(Person { id, cloud });
            }
        }
        v
    }

    #[test]
    fn empty_input_gives_clouds_without_people() {
        let layout = compute_layout(vec![], 400.0, 600.0, 1);
        assert_eq!(layout.clouds.len(), 3);
        assert!(layout.people.is_empty());
    }

    #[test]
    fn everybody_is_placed_inside_the_canvas() {
        let layout = compute_layout(crowd(5, 20, 60), 360.0, 640.0, 42);
        assert_eq!(layout.people.len(), 85);
        for p in &layout.people {
            assert!(p.x >= p.radius - 0.01 && p.x <= 360.0 - p.radius + 0.01, "x out: {p:?}");
            assert!(p.y >= p.radius - 0.01 && p.y <= 640.0 - p.radius + 0.01, "y out: {p:?}");
        }
    }

    #[test]
    fn same_seed_same_picture() {
        let a = compute_layout(crowd(3, 8, 20), 300.0, 500.0, 7);
        let b = compute_layout(crowd(3, 8, 20), 300.0, 500.0, 7);
        for (p, q) in a.people.iter().zip(b.people.iter()) {
            assert_eq!((p.id, p.x, p.y), (q.id, q.x, q.y));
        }
    }

    #[test]
    fn different_seed_different_picture() {
        let a = compute_layout(crowd(3, 8, 20), 300.0, 500.0, 7);
        let b = compute_layout(crowd(3, 8, 20), 300.0, 500.0, 8);
        assert!(a.people.iter().zip(b.people.iter()).any(|(p, q)| p.x != q.x));
    }

    #[test]
    fn close_people_are_nearer_to_the_center_than_group_people() {
        let layout = compute_layout(crowd(4, 12, 30), 360.0, 640.0, 3);
        let dist = |p: &PlacedPerson| ((p.x - 180.0) / 180.0).hypot((p.y - 320.0) / 320.0);
        let avg = |cloud: Cloud| {
            let v: Vec<f32> = layout.people.iter().filter(|p| p.cloud == cloud).map(dist).collect();
            v.iter().sum::<f32>() / v.len() as f32
        };
        assert!(avg(Cloud::Close) < avg(Cloud::Events));
        assert!(avg(Cloud::Events) < avg(Cloud::Groups));
    }

    #[test]
    fn a_crowd_of_moderate_size_does_not_overlap() {
        let layout = compute_layout(crowd(6, 25, 60), 360.0, 640.0, 11);
        for (i, p) in layout.people.iter().enumerate() {
            for q in layout.people.iter().skip(i + 1) {
                let d = (p.x - q.x).hypot(p.y - q.y);
                assert!(d >= (p.radius + q.radius) * 0.95, "{p:?} overlaps {q:?}");
            }
        }
    }

    #[test]
    fn degenerate_canvas_does_not_panic() {
        let layout = compute_layout(crowd(2, 2, 2), 0.0, 0.0, 1);
        assert_eq!(layout.people.len(), 6);
    }
}
