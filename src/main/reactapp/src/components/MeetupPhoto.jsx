import { useEffect, useState } from 'react'
import { fetchPhoto } from '../api/meetups'

export default function MeetupPhoto({ meetupId, photoId, alt }) {
    const [url, setUrl] = useState(null)
    const [failed, setFailed] = useState(false)

    useEffect(() => {
        const controller = new AbortController()
        let objectUrl = null
        fetchPhoto(meetupId, photoId, controller.signal).then(blob => {
            if (controller.signal.aborted) return
            objectUrl = URL.createObjectURL(blob)
            setUrl(objectUrl)
        }).catch(() => { if (!controller.signal.aborted) setFailed(true) })
        return () => {
            controller.abort()
            if (objectUrl) URL.revokeObjectURL(objectUrl)
        }
    }, [meetupId, photoId])

    if (failed) return <span className="meetup-photo-empty">사진을 불러오지 못했습니다</span>
    if (!url) return <span className="meetup-photo-empty" aria-busy="true">불러오는 중...</span>
    return <img src={url} alt={alt} />
}
