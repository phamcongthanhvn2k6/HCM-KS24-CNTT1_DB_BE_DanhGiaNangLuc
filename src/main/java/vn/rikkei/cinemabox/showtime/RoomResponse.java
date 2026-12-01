package vn.rikkei.cinemabox.showtime;

public record RoomResponse(
        Long id,
        String name,
        Integer totalSeats,
        long showtimeCount) {

    public static RoomResponse from(Room room, long showtimeCount) {
        return new RoomResponse(room.getId(), room.getName(), room.getTotalSeats(), showtimeCount);
    }
}
